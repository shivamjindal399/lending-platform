package com.lending.auth.api.dto;

import jakarta.validation.constraints.NotBlank;

public record IntrospectRequest(@NotBlank String token) {

    @Override
    public String toString() {
        return "IntrospectRequest[token=******]";
    }
}
