package com.lending.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

class ServiceTokenFilterTest {

    private final TestKeys kycKeys = TestKeys.generate();
    private final ServiceTokenIssuer kycIssuer =
            new ServiceTokenIssuer("kyc-service", kycKeys.privateKey(), Duration.ofSeconds(60), Clock.systemUTC());
    private final Map<String, InternalAuthProperties.Caller> callers = Map.of(
            "kyc-service", new InternalAuthProperties.Caller(kycKeys.publicKey(), List.of("GET /internal/customers/*")));
    private final ServiceTokenFilter filter = new ServiceTokenFilter(
            new ServiceTokenVerifier("customer-service", callers, Clock.systemUTC()),
            new CallerAccessPolicy(callers),
            JsonMapper.builder().build());

    @Test
    void validTokenOnAllowedEndpointPassesAndRecordsCaller() throws Exception {
        MockHttpServletRequest request = request("GET", "/internal/customers/1", kycIssuer.issue("customer-service"));
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(request.getAttribute(ServiceTokenFilter.CALLER_ATTRIBUTE)).isEqualTo("kyc-service");
    }

    @Test
    void missingOrInvalidTokenGives401() throws Exception {
        for (String token : new String[] {null, "garbage", kycIssuer.issue("auth-service")}) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();

            filter.doFilter(request("GET", "/internal/customers/1", token), response, chain);

            assertThat(response.getStatus()).isEqualTo(401);
            assertThat(response.getContentAsString()).contains("SERVICE_UNAUTHORIZED");
            assertThat(chain.getRequest()).isNull();
        }
    }

    @Test
    void validTokenOnNotAllowedEndpointGives403() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request("PATCH", "/internal/customers/1", kycIssuer.issue("customer-service")), response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("SERVICE_FORBIDDEN");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void nonInternalPathsAreNotChecked() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(new MockHttpServletRequest("GET", "/actuator/health"), new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
    }

    private static MockHttpServletRequest request(String method, String path, String token) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        if (token != null) {
            request.addHeader("Authorization", "Bearer " + token);
        }
        return request;
    }
}
