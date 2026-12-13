package com.lending.auth.method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.lending.common.error.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;

class AuthMethodRegistryTest {

    @Test
    void picksMethodByTypeAndRejectsUnknownTypes() {
        AuthMethod mobileOtp = mock(AuthMethod.class);
        when(mobileOtp.type()).thenReturn("MOBILE_OTP");
        AuthMethodRegistry registry = new AuthMethodRegistry(List.of(mobileOtp));

        assertThat(registry.get("MOBILE_OTP")).isSameAs(mobileOtp);
        assertThatThrownBy(() -> registry.get("MPIN"))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(AuthErrorCode.UNSUPPORTED_AUTH_TYPE));
    }
}
