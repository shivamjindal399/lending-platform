package com.lending.common.api;

/** Machine-readable error code plus a human-readable message. Never contains stack traces. */
public record ApiError(String code, String message) {
}
