package com.lending.kyc;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import com.lending.common.security.ServiceTokenIssuer;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Whole KYC service against real MySQL, with Customer Service and the CKYC registry faked by WireMock.
 * Checks the async flow end to end: 202 -> background steps -> decision -> outbox -> customer status.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class KycFlowIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    /** One WireMock plays both Customer Service (/internal/customers) and CERSAI (/mock/cersai). */
    static final WireMockServer FAKES = new WireMockServer(WireMockConfiguration.options().dynamicPort());
    static final String[] KYC_KEYS = TestKeys.ecKeyPair();
    static final String[] BFF_KEYS = TestKeys.ecKeyPair();
    static final String[] DEV_KEYS = TestKeys.ecKeyPair();

    static {
        FAKES.start();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("kyc.encryption-key", () -> TestKeys.AES_KEY);
        registry.add("kyc.customer.base-url", FAKES::baseUrl);
        registry.add("kyc.cersai.base-url", FAKES::baseUrl);
        registry.add("kyc.cersai.read-timeout", () -> "500ms");
        registry.add("internal-auth.private-key", () -> KYC_KEYS[0]);
        registry.add("internal-auth.callers.bff-service.public-key", () -> BFF_KEYS[1]);
        registry.add("internal-auth.callers.dev-tester.public-key", () -> DEV_KEYS[1]);
    }

    @AfterAll
    static void stopFakes() {
        FAKES.stop();
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    private final JsonMapper json = JsonMapper.builder().build();
    private final ServiceTokenIssuer bff =
            new ServiceTokenIssuer("bff-service", BFF_KEYS[0], Duration.ofSeconds(60), Clock.systemUTC());

    @BeforeEach
    void stubs() {
        FAKES.resetAll();
        FAKES.stubFor(put(urlPathMatching("/internal/customers/.*/status"))
                .willReturn(okJson("{\"success\":true,\"data\":{}}")));
        FAKES.stubFor(post("/mock/cersai/search")
                .withRequestBody(matchingJsonPath("$.pan", matching("ABCDE1234F|LMNOP2345Q")))
                .willReturn(okJson("{\"found\":true,\"ckycNumber\":\"30012345678901\"}")));
        FAKES.stubFor(post("/mock/cersai/search")
                .withRequestBody(matchingJsonPath("$.pan", matching("PQRSX5678K")))
                .willReturn(okJson("{\"found\":false}")));
        FAKES.stubFor(post("/mock/cersai/search")
                .withRequestBody(matchingJsonPath("$.pan", matching("ERROR0000E")))
                .willReturn(aResponse().withStatus(503)));
        FAKES.stubFor(post("/mock/cersai/search")
                .withRequestBody(matchingJsonPath("$.pan", matching("TIMEO9999T")))
                .willReturn(okJson("{\"found\":false}").withFixedDelay(2_000)));
        FAKES.stubFor(post("/mock/cersai/download").willReturn(okJson("""
                {"ckycNumber":"30012345678901","fullName":"RAHUL SHARMA","dob":"1990-05-15","gender":"M",
                 "photoRef":"ckyc/photo/30012345678901.jpg",
                 "addresses":[{"type":"PERMANENT","line1":"12 MG Road","line2":"Indiranagar",
                               "city":"Bengaluru","state":"Karnataka","pincode":"560038"}]}""")));
    }

    @Test
    void matchingRecordIsVerifiedAndCustomerGetsPendingThenVerifiedWithKycAddress() throws Exception {
        String customerId = customer("Rahul Sharma", "1990-05-15", "ABCDE1234F", "REGISTERED");

        JsonNode started = initiate(customerId, 202);
        assertThat(started.at("/data/status").asString()).isEqualTo("IN_PROGRESS");
        String requestId = started.at("/data/kycRequestId").asString();

        JsonNode done = awaitFinal(requestId);
        assertThat(done.at("/data/status").asString()).isEqualTo("VERIFIED");
        assertThat(done.at("/data/result/referenceNumber").asString()).isEqualTo("XXXXXXXXXX8901");
        assertThat(done.at("/data/result/matchScores/name").asDouble()).isEqualTo(1.0);
        assertThat(done.at("/data/steps").findValuesAsString("step")).containsExactly("SEARCH", "DOWNLOAD", "MATCH");

        List<JsonNode> events = awaitStatusEvents(customerId, 2);
        assertThat(events.get(0).path("status").asString()).isEqualTo("KYC_PENDING");
        assertThat(events.get(1).path("status").asString()).isEqualTo("KYC_VERIFIED");
        assertThat(events.get(1).at("/kycAddress/source").asString()).isEqualTo("CKYC");
        assertThat(events.get(1).at("/kycAddress/address/pincode").asString()).isEqualTo("560038");
        assertThat(events.get(0).path("eventId").asString()).isNotEqualTo(events.get(1).path("eventId").asString());

        // PII hygiene: provider payloads are stored encrypted, the PAN is nowhere in clear text
        String auditDump = String.join("|", jdbc.queryForList(
                "select concat(request_payload_enc, coalesce(response_payload_enc,'')) from kyc_provider_calls "
                        + "where request_id = ?", String.class, requestId));
        assertThat(auditDump).isNotBlank().doesNotContain("ABCDE1234F").doesNotContain("RAHUL");
        assertThat(jdbc.queryForObject("select count(*) from kyc_documents where request_id = ?", Integer.class,
                requestId)).isEqualTo(1);
    }

    @Test
    void panNotInRegistryIsRejected() throws Exception {
        String customerId = customer("Rahul Sharma", "1990-05-15", "PQRSX5678K", "REGISTERED");

        JsonNode done = awaitFinal(initiate(customerId, 202).at("/data/kycRequestId").asString());

        assertThat(done.at("/data/status").asString()).isEqualTo("REJECTED");
        assertThat(done.at("/data/failureCode").asString()).isEqualTo("CKYC_NOT_FOUND");
        assertThat(awaitStatusEvents(customerId, 2).get(1).path("status").asString()).isEqualTo("KYC_REJECTED");
    }

    @Test
    void differentNameIsRejectedAsNameMismatch() throws Exception {
        String customerId = customer("Priya Verma", "1990-05-15", "LMNOP2345Q", "REGISTERED");

        JsonNode done = awaitFinal(initiate(customerId, 202).at("/data/kycRequestId").asString());

        assertThat(done.at("/data/status").asString()).isEqualTo("REJECTED");
        assertThat(done.at("/data/failureCode").asString()).isEqualTo("NAME_MISMATCH");
    }

    @Test
    void registryDownIsRetriedThenFailedAndCustomerGoesBackToRegistered() throws Exception {
        String customerId = customer("Rahul Sharma", "1990-05-15", "ERROR0000E", "REGISTERED");

        JsonNode done = awaitFinal(initiate(customerId, 202).at("/data/kycRequestId").asString());

        assertThat(done.at("/data/status").asString()).isEqualTo("FAILED");
        assertThat(done.at("/data/failureCode").asString()).isEqualTo("REGISTRY_UNAVAILABLE");
        assertThat(done.at("/data/steps").findValuesAsString("status")).containsExactly("FAILED", "FAILED", "FAILED");
        assertThat(awaitStatusEvents(customerId, 2).get(1).path("status").asString()).isEqualTo("REGISTERED");
    }

    @Test
    void registryTimeoutIsTreatedAsTransient() throws Exception {
        String customerId = customer("Rahul Sharma", "1990-05-15", "TIMEO9999T", "REGISTERED");

        JsonNode done = awaitFinal(initiate(customerId, 202).at("/data/kycRequestId").asString());

        assertThat(done.at("/data/status").asString()).isEqualTo("FAILED");
        assertThat(done.at("/data/steps").findValuesAsString("errorCode")).containsOnly("REGISTRY_TIMEOUT");
    }

    @Test
    void secondInitiateWhileRunningIsRejected() throws Exception {
        FAKES.stubFor(post("/mock/cersai/search")
                .withRequestBody(matchingJsonPath("$.pan", matching("SLOWW1111S")))
                .willReturn(okJson("{\"found\":false}").withFixedDelay(400)));
        String customerId = customer("Rahul Sharma", "1990-05-15", "SLOWW1111S", "REGISTERED");

        String requestId = initiate(customerId, 202).at("/data/kycRequestId").asString();
        JsonNode second = initiate(customerId, 409);

        assertThat(second.at("/error/code").asString()).isEqualTo("KYC_ALREADY_IN_PROGRESS");
        awaitFinal(requestId);
    }

    @Test
    void alreadyVerifiedCustomerCannotStartAgainAndHistoryListsAttempts() throws Exception {
        String customerId = customer("Rahul Sharma", "1990-05-15", "ABCDE1234F", "REGISTERED");
        awaitFinal(initiate(customerId, 202).at("/data/kycRequestId").asString());
        customer(customerId, "Rahul Sharma", "1990-05-15", "ABCDE1234F", "KYC_VERIFIED");

        assertThat(initiate(customerId, 409).at("/error/code").asString()).isEqualTo("KYC_ALREADY_VERIFIED");

        JsonNode history = call(MockMvcRequestBuilders.get("/internal/kyc/customers/{id}/history", customerId), 200);
        assertThat(history.at("/data").size()).isEqualTo(1);
        JsonNode latest = call(MockMvcRequestBuilders.get("/internal/kyc/customers/{id}/latest", customerId), 200);
        assertThat(latest.at("/data/status").asString()).isEqualTo("VERIFIED");
    }

    @Test
    void unknownOrDisabledTypeIsRejectedAndUnsignedCallsAreRefused() throws Exception {
        String customerId = customer("Rahul Sharma", "1990-05-15", "ABCDE1234F", "REGISTERED");

        JsonNode okyc = call(MockMvcRequestBuilders.post("/internal/kyc/okyc/initiate")
                .header("X-Customer-Id", customerId), 400);
        assertThat(okyc.at("/error/code").asString()).isEqualTo("KYC_TYPE_NOT_SUPPORTED");

        mockMvc.perform(MockMvcRequestBuilders.post("/internal/kyc/ckyc/initiate").header("X-Customer-Id", customerId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("SERVICE_UNAUTHORIZED"));
    }

    // ---- helpers ----

    private String customer(String name, String dob, String pan, String status) {
        return customer(UUID.randomUUID().toString(), name, dob, pan, status);
    }

    /** Stubs Customer Service's kyc-profile for this customer. */
    private String customer(String id, String name, String dob, String pan, String status) {
        FAKES.stubFor(get(urlEqualTo("/internal/customers/" + id + "/kyc-profile")).willReturn(okJson("""
                {"success":true,"data":{"customerId":"%s","fullName":"%s","dob":"%s","gender":"M",
                 "pan":"%s","status":"%s"}}""".formatted(id, name, dob, pan, status))));
        return id;
    }

    private JsonNode initiate(String customerId, int expectedStatus) throws Exception {
        return call(MockMvcRequestBuilders.post("/internal/kyc/ckyc/initiate").header("X-Customer-Id", customerId),
                expectedStatus);
    }

    private JsonNode call(MockHttpServletRequestBuilder request,
                          int expectedStatus) throws Exception {
        String body = mockMvc.perform(request.header("Authorization", "Bearer " + bff.issue("kyc-service")))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private JsonNode awaitFinal(String requestId) throws Exception {
        long deadline = System.currentTimeMillis() + 10_000;
        while (true) {
            JsonNode response = call(MockMvcRequestBuilders.get("/internal/kyc/requests/{id}", requestId), 200);
            if (!"IN_PROGRESS".equals(response.at("/data/status").asString())) {
                return response;
            }
            if (System.currentTimeMillis() > deadline) {
                throw new AssertionError("KYC request still IN_PROGRESS after 10 s");
            }
            Thread.sleep(100);
        }
    }

    /** Status events the fake Customer Service received for this customer, in arrival order. */
    private List<JsonNode> awaitStatusEvents(String customerId, int expected) throws Exception {
        long deadline = System.currentTimeMillis() + 10_000;
        while (true) {
            List<LoggedRequest> requests = FAKES.findAll(putRequestedFor(
                    urlEqualTo("/internal/customers/" + customerId + "/status")));
            if (requests.size() >= expected) {
                return requests.stream().map(r -> json.readTree(r.getBodyAsString())).toList();
            }
            if (System.currentTimeMillis() > deadline) {
                throw new AssertionError("Expected " + expected + " status events, got " + requests.size());
            }
            Thread.sleep(100);
        }
    }
}
