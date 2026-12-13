package com.lending.auth.api;

import com.lending.auth.api.dto.IntrospectRequest;
import com.lending.auth.api.dto.IntrospectResponse;
import com.lending.auth.api.dto.RefreshRequest;
import com.lending.auth.api.dto.TokenResponse;
import com.lending.auth.method.AuthFlowService;
import com.lending.auth.method.ClientInfo;
import com.lending.auth.method.InitiateResult;
import com.lending.common.api.ApiResponse;
import com.lending.common.web.Headers;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal API, called by the BFF (protected by the service-token filter).
 * authType selects the login method; the body holds that method's own fields.
 */
@RestController
@RequestMapping("/internal/auth")
public class AuthController {

    private final AuthFlowService authFlow;

    public AuthController(AuthFlowService authFlow) {
        this.authFlow = authFlow;
    }

    /** MOBILE_OTP body: {"mobile": "9876543210"} */
    @PostMapping("/initiate")
    public ApiResponse<InitiateResult> initiate(@RequestParam String authType,
                                                @RequestBody Map<String, String> body,
                                                HttpServletRequest request) {
        return ApiResponse.ok(authFlow.initiate(authType, body, ClientInfo.from(request)));
    }

    /** MOBILE_OTP body: {"mobile": "9876543210", "otp": "123456"} */
    @PostMapping("/verify")
    public ApiResponse<TokenResponse> verify(@RequestParam String authType,
                                             @RequestBody Map<String, String> body,
                                             HttpServletRequest request) {
        return ApiResponse.ok(authFlow.verify(authType, body, ClientInfo.from(request)));
    }

    @PostMapping("/refresh")
    public ApiResponse<TokenResponse> refresh(@Valid @RequestBody RefreshRequest body, HttpServletRequest request) {
        return ApiResponse.ok(authFlow.refresh(body.refreshToken(), ClientInfo.from(request)));
    }

    /** The BFF passes the session id it resolved from the caller's access token. */
    @PostMapping("/logout")
    public ApiResponse<Map<String, Boolean>> logout(@RequestHeader(Headers.SESSION_ID) String sessionId,
                                                    HttpServletRequest request) {
        authFlow.logout(sessionId, ClientInfo.from(request));
        return ApiResponse.ok(Map.of("loggedOut", true));
    }

    @PostMapping("/introspect")
    public ApiResponse<IntrospectResponse> introspect(@Valid @RequestBody IntrospectRequest body) {
        return ApiResponse.ok(authFlow.introspect(body.token()));
    }
}
