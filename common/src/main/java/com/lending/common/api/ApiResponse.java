package com.lending.common.api;

import com.lending.common.web.RequestIds;

/**
 * Uniform envelope returned by every service (and by the BFF to clients).
 * Exactly one of {@code data} or {@code error} is set.
 */
public record ApiResponse<T>(boolean success, T data, ApiError error, String requestId) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null, RequestIds.current());
    }

    public static <T> ApiResponse<T> fail(String code, String message) {
        return new ApiResponse<>(false, null, new ApiError(code, message), RequestIds.current());
    }
}
