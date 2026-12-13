package com.lending.auth.api.dto;

import jakarta.validation.constraints.NotBlank;

public record DevTokenRequest(@NotBlank String userId, @NotBlank String sessionId) {
}
