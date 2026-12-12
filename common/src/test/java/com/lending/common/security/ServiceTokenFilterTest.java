package com.lending.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.lending.common.web.Headers;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

class ServiceTokenFilterTest {

    private final ServiceTokenFilter filter = new ServiceTokenFilter(
            new InternalAuthProperties("self", Map.of("bff-service", "bff-secret", "kyc-service", "kyc-secret")),
            JsonMapper.builder().build());

    @Test
    void knownTokenPassesAndRecordsCaller() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/customers/1");
        request.addHeader(Headers.SERVICE_TOKEN, "kyc-secret");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(request.getAttribute(ServiceTokenFilter.CALLER_ATTRIBUTE)).isEqualTo("kyc-service");
    }

    @Test
    void missingOrWrongTokenIsRejected() throws Exception {
        for (String token : new String[] {null, "wrong"}) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/customers/1");
            if (token != null) {
                request.addHeader(Headers.SERVICE_TOKEN, token);
            }
            MockHttpServletResponse response = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();

            filter.doFilter(request, response, chain);

            assertThat(response.getStatus()).isEqualTo(401);
            assertThat(response.getContentAsString()).contains("SERVICE_UNAUTHORIZED");
            assertThat(chain.getRequest()).isNull();
        }
    }

    @Test
    void nonInternalPathsAreNotChecked() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/health");
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
    }
}
