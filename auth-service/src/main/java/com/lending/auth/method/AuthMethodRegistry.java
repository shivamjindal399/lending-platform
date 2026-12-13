package com.lending.auth.method;

import com.lending.common.error.ApiException;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Spring injects every AuthMethod bean; this picks the one matching the requested authType. */
@Component
public class AuthMethodRegistry {

    private final Map<String, AuthMethod> methodsByType;

    public AuthMethodRegistry(List<AuthMethod> methods) {
        this.methodsByType = methods.stream().collect(Collectors.toUnmodifiableMap(AuthMethod::type, Function.identity()));
    }

    public AuthMethod get(String authType) {
        AuthMethod method = authType == null ? null : methodsByType.get(authType);
        if (method == null) {
            throw new ApiException(AuthErrorCode.UNSUPPORTED_AUTH_TYPE);
        }
        return method;
    }
}
