package com.lending.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lending.common.security.ServiceTokenIssuer;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CustomerIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    static final String[] BFF = ecKeyPair();
    static final String[] KYC = ecKeyPair();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("customer.encryption-key", CustomerIntegrationTest::randomKey);
        registry.add("customer.hmac-key", CustomerIntegrationTest::randomKey);
        registry.add("internal-auth.callers.bff-service.public-key", () -> BFF[1]);
        registry.add("internal-auth.callers.kyc-service.public-key", () -> KYC[1]);
        registry.add("internal-auth.callers.dev-tester.public-key", () -> ecKeyPair()[1]);
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    private final JsonMapper json = JsonMapper.builder().build();
    private final ServiceTokenIssuer bff = issuer("bff-service", BFF[0]);
    private final ServiceTokenIssuer kyc = issuer("kyc-service", KYC[0]);

    @Test
    void registerEncryptsPiiMasksPanAndRecordsHistory() throws Exception {
        String userId = UUID.randomUUID().toString();

        String customerId = id(register(userId, "ABCDE1234F", null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("REGISTERED"))
                .andExpect(jsonPath("$.data.pan").value("XXXXX1234X"))
                .andExpect(jsonPath("$.data.mobile").value("9000000001"))
                .andExpect(jsonPath("$.data.addresses[0].type").value("CURRENT")));

        var row = jdbc.queryForMap("select pan_encrypted, dob_encrypted, pan_hash from customers where id = ?", customerId);
        assertThat((String) row.get("pan_encrypted")).doesNotContain("ABCDE1234F");
        assertThat((String) row.get("dob_encrypted")).doesNotContain("1990");
        assertThat((String) row.get("pan_hash")).hasSize(64);
        assertThat(jdbc.queryForObject("select to_status from customer_status_history where customer_id = ?",
                String.class, customerId)).isEqualTo("REGISTERED");
    }

    @Test
    void idempotentRegistration() throws Exception {
        String userId = UUID.randomUUID().toString();
        String first = id(register(userId, "BBBBB1111B", "key-1").andExpect(status().isCreated()));

        // same key, same body -> same customer, nothing new created
        assertThat(id(register(userId, "BBBBB1111B", "key-1").andExpect(status().isOk()))).isEqualTo(first);
        // same key, different body -> rejected
        register(userId, "BBBBB2222B", "key-1").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error.code").value("IDEMPOTENCY_KEY_REUSED"));
        // no key, user already registered -> conflict
        register(userId, "BBBBB1111B", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CUSTOMER_ALREADY_REGISTERED"));
        assertThat(jdbc.queryForObject("select count(*) from customers where user_id = ?", Integer.class, userId))
                .isEqualTo(1);
    }

    @Test
    void panMustBeUniqueAcrossCustomers() throws Exception {
        register(UUID.randomUUID().toString(), "CCCCC1111C", null).andExpect(status().isCreated());
        register(UUID.randomUUID().toString(), "ccccc1111c", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PAN_ALREADY_REGISTERED"));
    }

    @Test
    void validationAndEligibility() throws Exception {
        perform(bff, post("/internal/customers", UUID.randomUUID().toString())
                .content(body("BAD", "1990-05-15")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.message").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("BAD"))));
        perform(bff, post("/internal/customers", UUID.randomUUID().toString())
                .content(body("DDDDD1111D", "2015-01-01")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error.code").value("NOT_ELIGIBLE_AGE"));
    }

    @Test
    void kycStatusEventsAreIdempotentAndLockKycFields() throws Exception {
        String customerId = id(register(UUID.randomUUID().toString(), "EEEEE1111E", null));

        sendStatus(customerId, "KYC_PENDING", "evt-1", null).andExpect(status().isOk());
        sendStatus(customerId, "KYC_VERIFIED", "evt-2",
                "{\"source\":\"CKYC\",\"address\":{\"line1\":\"12 MG Road\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\",\"pincode\":\"560038\"}}")
                .andExpect(jsonPath("$.data.status").value("KYC_VERIFIED"))
                .andExpect(jsonPath("$.data.kycVerifiedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.addresses[?(@.type=='KYC')].source").value("CKYC"));
        // same event delivered again -> ignored, still one history row for it
        sendStatus(customerId, "KYC_VERIFIED", "evt-2", null).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from customer_status_history where customer_id = ?",
                Integer.class, customerId)).isEqualTo(3);
        // illegal move
        sendStatus(customerId, "KYC_REJECTED", "evt-3", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATUS_TRANSITION"));
        // name is now read-only, email still editable
        patch(customerId, "{\"fullName\":\"Someone Else\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("KYC_FIELDS_LOCKED"));
        patch(customerId, "{\"email\":\"new@mail.com\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("new@mail.com"));
    }

    @Test
    void staleVersionIsRejected() throws Exception {
        String customerId = id(register(UUID.randomUUID().toString(), "FFFFF1111F", null));
        patch(customerId, "{\"email\":\"a@mail.com\",\"version\":0}").andExpect(status().isOk());
        patch(customerId, "{\"email\":\"b@mail.com\",\"version\":0}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));
    }

    @Test
    void onlyKycServiceMayReadUnmaskedPii() throws Exception {
        String customerId = id(register(UUID.randomUUID().toString(), "GGGGG1111G", null));

        perform(kyc, MockMvcRequestBuilders.get("/internal/customers/" + customerId + "/kyc-profile"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.pan").value("GGGGG1111G"));
        perform(bff, MockMvcRequestBuilders.get("/internal/customers/" + customerId + "/kyc-profile"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("SERVICE_FORBIDDEN"));
        perform(kyc, MockMvcRequestBuilders.patch("/internal/customers/" + customerId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"x@mail.com\"}"))
                .andExpect(status().isForbidden());
    }

    // ---- helpers ----

    private ResultActions register(String userId, String pan, String idempotencyKey) throws Exception {
        MockHttpServletRequestBuilder request = post("/internal/customers", userId).content(body(pan, "1990-05-15"));
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        return perform(bff, request);
    }

    private ResultActions sendStatus(String customerId, String status, String eventId, String kycAddress) throws Exception {
        String body = "{\"status\":\"" + status + "\",\"eventId\":\"" + eventId + "\",\"reason\":\"test\""
                + (kycAddress == null ? "" : ",\"kycAddress\":" + kycAddress) + "}";
        return perform(kyc, MockMvcRequestBuilders.request(HttpMethod.PUT, "/internal/customers/" + customerId + "/status")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions patch(String customerId, String body) throws Exception {
        return perform(bff, MockMvcRequestBuilders.patch("/internal/customers/" + customerId)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static MockHttpServletRequestBuilder post(String path, String userId) {
        return MockMvcRequestBuilders.post(path).contentType(MediaType.APPLICATION_JSON)
                .header("X-User-Id", userId).header("X-User-Mobile", "9000000001");
    }

    private ResultActions perform(ServiceTokenIssuer caller, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + caller.issue("customer-service")));
    }

    private String id(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).get("data").get("customerId").asString();
    }

    private static String body(String pan, String dob) {
        return """
                {"fullName":"Rahul Sharma","dob":"%s","gender":"MALE","email":"rahul@mail.com","pan":"%s",
                 "currentAddress":{"line1":"1 Main St","city":"Pune","state":"Maharashtra","pincode":"411001"}}
                """.formatted(dob, pan);
    }

    private static ServiceTokenIssuer issuer(String name, String privateKey) {
        return new ServiceTokenIssuer(name, privateKey, Duration.ofSeconds(60), Clock.systemUTC());
    }

    private static String randomKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }

    static String[] ecKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            KeyPair pair = generator.generateKeyPair();
            return new String[] {Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()),
                    Base64.getEncoder().encodeToString(pair.getPublic().getEncoded())};
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
