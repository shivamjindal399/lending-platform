package com.lending.bff;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.lending.common.security.ServiceTokenIssuer;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/**
 * The BFF against real MySQL (routes) and Redis (caches, rate limits), with Auth, Customer
 * and KYC faked by one WireMock server. Covers the gateway rules and the runtime route admin.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class BffIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    static final WireMockServer DOWNSTREAM = new WireMockServer(WireMockConfiguration.options().dynamicPort());
    static final TestTokens AUTH = new TestTokens();
    static final String[] BFF_KEYS = ecKeyPair();
    static final String[] DEV_KEYS = ecKeyPair();

    static {
        DOWNSTREAM.start();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.flyway.placeholders.auth_url", DOWNSTREAM::baseUrl);
        registry.add("spring.flyway.placeholders.customer_url", DOWNSTREAM::baseUrl);
        registry.add("spring.flyway.placeholders.kyc_url", DOWNSTREAM::baseUrl);
        registry.add("bff.auth.base-url", DOWNSTREAM::baseUrl);
        registry.add("internal-auth.private-key", () -> BFF_KEYS[0]);
        registry.add("internal-auth.callers.dev-tester.public-key", () -> DEV_KEYS[1]);
    }

    @AfterAll
    static void stop() {
        DOWNSTREAM.stop();
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    StringRedisTemplate redis;

    private final ServiceTokenIssuer devTester =
            new ServiceTokenIssuer("dev-tester", DEV_KEYS[0], Duration.ofSeconds(60), Clock.systemUTC());

    @BeforeEach
    void reset() {
        DOWNSTREAM.resetAll();
        DOWNSTREAM.stubFor(get("/.well-known/jwks.json").willReturn(okJson(AUTH.jwks())));
        redis.getConnectionFactory().getConnection().serverCommands().flushAll();
    }

    @Test
    void otpSendIsForwardedWithServiceTokenRequestIdAndAuthType() throws Exception {
        DOWNSTREAM.stubFor(post(urlEqualTo("/internal/auth/initiate?authType=MOBILE_OTP"))
                .willReturn(okJson("{\"success\":true,\"data\":{\"challengeId\":\"c1\"},\"requestId\":\"r\"}")));

        send(HttpMethod.POST, "/v1/auth/otp/send", null, "{\"mobile\":\"9000000001\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.challengeId").value("c1"))
                .andExpect(header().string("X-Request-Id", "test-request-0001"));

        DOWNSTREAM.verify(postRequestedFor(urlEqualTo("/internal/auth/initiate?authType=MOBILE_OTP"))
                .withHeader("Authorization", matching("Bearer eyJ.+"))
                .withHeader("X-Request-Id", equalTo("test-request-0001")));
    }

    @Test
    void fourthOtpForTheSameMobileIsRateLimited() throws Exception {
        DOWNSTREAM.stubFor(post(urlPathEqualTo("/internal/auth/initiate"))
                .willReturn(okJson("{\"success\":true,\"data\":{}}")));

        for (int i = 0; i < 3; i++) {
            send(HttpMethod.POST, "/v1/auth/otp/send", null, "{\"mobile\":\"9000000003\"}").andExpect(status().isOk());
        }
        send(HttpMethod.POST, "/v1/auth/otp/send", null, "{\"mobile\":\"9000000003\"}")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"));
        send(HttpMethod.POST, "/v1/auth/otp/send", null, "{\"mobile\":\"9000000004\"}").andExpect(status().isOk());

        DOWNSTREAM.verify(4, postRequestedFor(urlPathEqualTo("/internal/auth/initiate")));
    }

    @Test
    void protectedRouteRejectsMissingExpiredAndForgedTokens() throws Exception {
        send(HttpMethod.GET, "/v1/customers/me", null, null)
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error.code").value("TOKEN_MISSING"));
        send(HttpMethod.GET, "/v1/customers/me", AUTH.expired("u1", "s1"), null)
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error.code").value("TOKEN_EXPIRED"));
        send(HttpMethod.GET, "/v1/customers/me", new TestTokens().access("u1", "s1"), null)
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error.code").value("TOKEN_INVALID"));
    }

    @Test
    void kycBeforeRegistrationIsBlockedByTheBff() throws Exception {
        String token = loggedIn("u-new", "s-new", "9000000001");
        DOWNSTREAM.stubFor(get("/internal/customers/by-user/u-new").willReturn(aResponse().withStatus(404)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"success\":false,\"error\":{\"code\":\"CUSTOMER_NOT_FOUND\"}}")));

        send(HttpMethod.POST, "/v1/kyc/ckyc/initiate", token, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("CUSTOMER_NOT_REGISTERED"));

        DOWNSTREAM.verify(0, postRequestedFor(urlPathEqualTo("/internal/kyc/ckyc/initiate")));
    }

    @Test
    void identityHeadersComeFromTheTokenNeverFromTheClient() throws Exception {
        String token = loggedIn("u-real", "s-real", "9000000001");
        DOWNSTREAM.stubFor(get("/internal/customers/by-user/u-real").willReturn(aResponse().withStatus(404)
                .withHeader("Content-Type", "application/json").withBody("{\"success\":false}")));
        DOWNSTREAM.stubFor(post("/internal/customers").willReturn(aResponse().withStatus(201)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"success\":true,\"data\":{\"customerId\":\"c-real\"}}")));

        mockMvc.perform(request(HttpMethod.POST, "/v1/customers/register")
                        .header("Authorization", "Bearer " + token)
                        .header("X-User-Id", "someone-else")
                        .header("Idempotency-Key", "idem-1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"Rahul Sharma\"}"))
                .andExpect(status().isCreated());

        DOWNSTREAM.verify(postRequestedFor(urlEqualTo("/internal/customers"))
                .withHeader("X-User-Id", equalTo("u-real"))
                .withHeader("X-User-Mobile", equalTo("9000000001"))
                .withHeader("Idempotency-Key", equalTo("idem-1"))
                .withRequestBody(equalTo("{\"fullName\":\"Rahul Sharma\"}")));
    }

    @Test
    void registeredCustomerReachesProfileAndWrongStateIsRejected() throws Exception {
        String token = loggedIn("u-c", "s-c", "9000000001");
        customer("u-c", "c-1", "KYC_VERIFIED");
        DOWNSTREAM.stubFor(get("/internal/customers/c-1")
                .willReturn(okJson("{\"success\":true,\"data\":{\"customerId\":\"c-1\",\"status\":\"KYC_VERIFIED\"}}")));

        send(HttpMethod.GET, "/v1/customers/me", token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.customerId").value("c-1"));
        send(HttpMethod.POST, "/v1/kyc/ckyc/initiate", token, null)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("INVALID_CUSTOMER_STATE"));
    }

    @Test
    void logoutEndsTheSessionImmediately() throws Exception {
        String token = loggedIn("u-l", "s-l", "9000000001");
        customer("u-l", "c-l", "REGISTERED");
        DOWNSTREAM.stubFor(get("/internal/customers/c-l").willReturn(okJson("{\"success\":true,\"data\":{}}")));
        DOWNSTREAM.stubFor(post("/internal/auth/logout").willReturn(okJson("{\"success\":true,\"data\":{}}")));

        send(HttpMethod.GET, "/v1/customers/me", token, null).andExpect(status().isOk()); // session now cached
        send(HttpMethod.POST, "/v1/auth/logout", token, null).andExpect(status().isOk());
        DOWNSTREAM.stubFor(post("/internal/auth/introspect").willReturn(okJson(
                "{\"success\":true,\"data\":{\"active\":false}}")));

        send(HttpMethod.GET, "/v1/customers/me", token, null)
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error.code").value("SESSION_REVOKED"));
        DOWNSTREAM.verify(postRequestedFor(urlEqualTo("/internal/auth/logout")).withHeader("X-Session-Id", equalTo("s-l")));
    }

    @Test
    void newRouteAddedAtRuntimeWorksWithoutRedeploy() throws Exception {
        String token = loggedIn("u-h", "s-h", "9000000001");
        customer("u-h", "c-h", "KYC_VERIFIED");
        DOWNSTREAM.stubFor(get("/internal/kyc/customers/c-h/history")
                .willReturn(okJson("{\"success\":true,\"data\":[{\"status\":\"VERIFIED\"}]}")));

        send(HttpMethod.GET, "/v1/kyc/history", token, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("ROUTE_NOT_FOUND"));

        mockMvc.perform(request(HttpMethod.POST, "/internal/admin/routes")
                        .header("Authorization", "Bearer " + devTester.issue("bff-service"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"httpMethod":"GET","publicPath":"/v1/kyc/history","serviceName":"kyc-service",
                                 "downstreamMethod":"GET","downstreamPath":"/internal/kyc/customers/{customerId}/history",
                                 "rules":[{"type":"AUTH_REQUIRED"},{"type":"RESOLVE_CUSTOMER","params":{"required":true}}]}"""))
                .andExpect(status().isCreated());

        send(HttpMethod.GET, "/v1/kyc/history", token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].status").value("VERIFIED"));
    }

    @Test
    void adminApiNeedsAServiceToken() throws Exception {
        mockMvc.perform(request(HttpMethod.POST, "/internal/admin/routes/refresh"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void downstreamFailuresAreMaskedAndGetIsRetriedOnce() throws Exception {
        String token = loggedIn("u-e", "s-e", "9000000001");
        customer("u-e", "c-e", "REGISTERED");
        DOWNSTREAM.stubFor(get("/internal/kyc/customers/c-e/latest").willReturn(aResponse().withStatus(500)
                .withBody("<html>java.lang.NullPointerException at com.lending...</html>")));

        send(HttpMethod.GET, "/v1/kyc/status", token, null)
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error.code").value("DOWNSTREAM_ERROR"))
                .andExpect(jsonPath("$.error.message").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("NullPointer"))));

        DOWNSTREAM.stubFor(get("/internal/kyc/customers/c-e/latest").willReturn(aResponse().withStatus(503)));
        send(HttpMethod.GET, "/v1/kyc/status", token, null).andExpect(status().isBadGateway());
        DOWNSTREAM.verify(3, getRequestedFor(urlEqualTo("/internal/kyc/customers/c-e/latest"))); // 1 + (1 + 1 retry)
    }

    // ---- helpers ----

    /** A valid access token whose session Auth reports as active. */
    private String loggedIn(String userId, String sessionId, String mobile) {
        String token = AUTH.access(userId, sessionId);
        DOWNSTREAM.stubFor(post("/internal/auth/introspect")
                .withRequestBody(matching(".*" + token.substring(token.length() - 20) + ".*"))
                .willReturn(okJson("{\"success\":true,\"data\":{\"active\":true,\"userId\":\"%s\",\"sessionId\":\"%s\",\"mobile\":\"%s\"}}"
                        .formatted(userId, sessionId, mobile))));
        return token;
    }

    private void customer(String userId, String customerId, String status) {
        DOWNSTREAM.stubFor(get("/internal/customers/by-user/" + userId).willReturn(okJson(
                "{\"success\":true,\"data\":{\"customerId\":\"%s\",\"status\":\"%s\"}}".formatted(customerId, status))));
    }

    private ResultActions send(HttpMethod method, String path, String token, String body) throws Exception {
        MockHttpServletRequestBuilder request = request(method, path).header("X-Request-Id", "test-request-0001");
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(request);
    }

    private static String[] ecKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            KeyPair pair = generator.generateKeyPair();
            return new String[] {
                    Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()),
                    Base64.getEncoder().encodeToString(pair.getPublic().getEncoded())};
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
