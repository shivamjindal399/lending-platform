package com.lending.auth;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.lending.common.security.ServiceTokenIssuer;
import java.time.Clock;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Whole service against a real MySQL (Testcontainers) and a fake SMS gateway (WireMock),
 * through the real HTTP layer including the service-token filter.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AuthFlowIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    static final WireMockServer SMS = new WireMockServer(WireMockConfiguration.options().dynamicPort());
    static final String[] BFF_KEYS = TestFixtures.ecKeyPair();
    static final String[] DEV_TESTER_KEYS = TestFixtures.ecKeyPair();
    static final String[] JWT_KEYS = TestFixtures.ecKeyPair();

    static {
        SMS.start();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("auth.sms.base-url", SMS::baseUrl);
        registry.add("auth.hmac-key", () -> TestFixtures.HMAC_KEY);
        registry.add("auth.tokens.private-key", () -> JWT_KEYS[0]);
        registry.add("auth.tokens.public-key", () -> JWT_KEYS[1]);
        registry.add("auth.dev-endpoints-enabled", () -> "true");
        registry.add("internal-auth.callers.bff-service.public-key", () -> BFF_KEYS[1]);
        registry.add("internal-auth.callers.dev-tester.public-key", () -> DEV_TESTER_KEYS[1]);
    }

    @AfterAll
    static void stopSms() {
        SMS.stop();
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    private final JsonMapper json = JsonMapper.builder().build();
    private final ServiceTokenIssuer bff =
            new ServiceTokenIssuer("bff-service", BFF_KEYS[0], Duration.ofSeconds(60), Clock.systemUTC());
    private final ServiceTokenIssuer devTester =
            new ServiceTokenIssuer("dev-tester", DEV_TESTER_KEYS[0], Duration.ofSeconds(60), Clock.systemUTC());

    @BeforeEach
    void resetSms() {
        SMS.resetAll();
        SMS.stubFor(post("/mock/sms/send").willReturn(aResponse().withStatus(200)));
    }

    @Test
    void fullLoginRefreshLogoutJourney() throws Exception {
        String mobile = "9000000001";

        // 1. send OTP
        call("/internal/auth/initiate?authType=MOBILE_OTP", "{\"mobile\":\"" + mobile + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.challengeId").isNotEmpty());
        String otp = lastOtpSentTo(mobile);
        assertThat(jdbc.queryForObject(
                "select secret_hash from auth_challenges where identity_value = ?", String.class, mobile))
                .as("OTP stored only as a hash").isNotEqualTo(otp).hasSize(64);

        // 2. verify -> tokens, new user created
        JsonNode tokens = data(call("/internal/auth/verify?authType=MOBILE_OTP",
                "{\"mobile\":\"" + mobile + "\",\"otp\":\"" + otp + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newUser").value(true))
                .andExpect(jsonPath("$.data.accessTokenExpiresIn").value(900)));
        String userId = tokens.get("userId").asString();
        String sessionId = tokens.get("sessionId").asString();
        String accessToken = tokens.get("accessToken").asString();
        String refreshToken = tokens.get("refreshToken").asString();

        // 3. introspect -> active with mobile (what the BFF needs)
        call("/internal/auth/introspect", "{\"token\":\"" + accessToken + "\"}")
                .andExpect(jsonPath("$.data.active").value(true))
                .andExpect(jsonPath("$.data.userId").value(userId))
                .andExpect(jsonPath("$.data.mobile").value(mobile));

        // 4. refresh rotates: new token works, old one is dead
        String newRefresh = data(call("/internal/auth/refresh", "{\"refreshToken\":\"" + refreshToken + "\"}")
                .andExpect(status().isOk())).get("refreshToken").asString();
        assertThat(newRefresh).isNotEqualTo(refreshToken);
        call("/internal/auth/refresh", "{\"refreshToken\":\"" + refreshToken + "\"}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_REFRESH_TOKEN"));

        // 5. logout -> access token no longer active, refresh token rejected
        mockMvc.perform(MockMvcRequestBuilders.post("/internal/auth/logout")
                        .header("Authorization", "Bearer " + bff.issue("auth-service"))
                        .header("X-Session-Id", sessionId))
                .andExpect(status().isOk());
        call("/internal/auth/introspect", "{\"token\":\"" + accessToken + "\"}")
                .andExpect(jsonPath("$.data.active").value(false))
                .andExpect(jsonPath("$.data.userId").doesNotExist());
        call("/internal/auth/refresh", "{\"refreshToken\":\"" + newRefresh + "\"}")
                .andExpect(status().isUnauthorized());

        // 6. second login with the same mobile -> same user, not a new one
        SMS.resetRequests();
        jdbc.update("update auth_challenges set created_at = created_at - interval 1 minute where identity_value = ?",
                mobile); // skip the 30 s resend cooldown
        call("/internal/auth/initiate?authType=MOBILE_OTP", "{\"mobile\":\"" + mobile + "\"}");
        call("/internal/auth/verify?authType=MOBILE_OTP",
                "{\"mobile\":\"" + mobile + "\",\"otp\":\"" + lastOtpSentTo(mobile) + "\"}")
                .andExpect(jsonPath("$.data.newUser").value(false))
                .andExpect(jsonPath("$.data.userId").value(userId));
    }

    @Test
    void threeWrongOtpsLockTheChallenge() throws Exception {
        String mobile = "9000000002";
        call("/internal/auth/initiate?authType=MOBILE_OTP", "{\"mobile\":\"" + mobile + "\"}");
        String wrong = "000000".equals(lastOtpSentTo(mobile)) ? "111111" : "000000";
        String body = "{\"mobile\":\"" + mobile + "\",\"otp\":\"" + wrong + "\"}";

        call("/internal/auth/verify?authType=MOBILE_OTP", body)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("OTP_INVALID"));
        call("/internal/auth/verify?authType=MOBILE_OTP", body)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("OTP_INVALID"));
        call("/internal/auth/verify?authType=MOBILE_OTP", body)
                .andExpect(status().isLocked()).andExpect(jsonPath("$.error.code").value("OTP_LOCKED"));

        assertThat(jdbc.queryForObject(
                "select count(*) from auth_audit_events where identity_value = ? and event_type = 'VERIFY_FAILED'",
                Integer.class, mobile)).as("failed attempts are audited despite the error response").isEqualTo(3);
    }

    @Test
    void resendWithinCooldownIsRejected() throws Exception {
        String mobile = "9000000003";
        call("/internal/auth/initiate?authType=MOBILE_OTP", "{\"mobile\":\"" + mobile + "\"}")
                .andExpect(status().isOk());
        call("/internal/auth/initiate?authType=MOBILE_OTP", "{\"mobile\":\"" + mobile + "\"}")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("OTP_RESEND_COOLDOWN"));
    }

    @Test
    void internalApisRequireAValidServiceToken() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/internal/auth/initiate?authType=MOBILE_OTP")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mobile\":\"9000000004\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("SERVICE_UNAUTHORIZED"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }

    @Test
    void jwksIsPublicAndHasNoPrivateKey() throws Exception {
        mockMvc.perform(get("/.well-known/jwks.json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kty").value("EC"))
                .andExpect(jsonPath("$.keys[0].d").doesNotExist());
    }

    @Test
    void devEndpointIssuesAnExpiredToken() throws Exception {
        String expired = data(call(devTester, "/internal/dev/tokens/expired", "{\"userId\":\"u1\",\"sessionId\":\"s1\"}")
                .andExpect(status().isOk())).get("accessToken").asString();

        call("/internal/auth/introspect", "{\"token\":\"" + expired + "\"}")
                .andExpect(jsonPath("$.data.active").value(false));
    }

    @Test
    void bffIsNotAllowedToCallDevEndpoints() throws Exception {
        call("/internal/dev/tokens/expired", "{\"userId\":\"u1\",\"sessionId\":\"s1\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("SERVICE_FORBIDDEN"));
    }

    private ResultActions call(String path, String body) throws Exception {
        return call(bff, path, body);
    }

    private ResultActions call(ServiceTokenIssuer caller, String path, String body) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.post(path)
                .header("Authorization", "Bearer " + caller.issue("auth-service"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private JsonNode data(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).get("data");
    }

    private String lastOtpSentTo(String mobile) {
        var requests = SMS.findAll(postRequestedFor(urlEqualTo("/mock/sms/send")));
        String body = requests.getLast().getBodyAsString();
        assertThat(body).contains(mobile);
        Matcher matcher = Pattern.compile("OTP is (\\d{6})").matcher(body);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
