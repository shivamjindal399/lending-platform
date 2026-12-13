package com.lending.auth.api;

import com.lending.auth.token.AccessTokenService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Standard JWKS endpoint. Public keys only, so it needs no service token (plain JSON, no envelope). */
@RestController
public class JwksController {

    private final AccessTokenService accessTokenService;

    public JwksController(AccessTokenService accessTokenService) {
        this.accessTokenService = accessTokenService;
    }

    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> jwks() {
        return accessTokenService.jwks();
    }
}
