package com.lending.auth.method;

import jakarta.servlet.http.HttpServletRequest;

/** Who is calling, from the device's point of view; stored on sessions and audit events. */
public record ClientInfo(String ipAddress, String userAgent, String deviceId) {

    public static ClientInfo from(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        String ip = forwarded != null && !forwarded.isBlank()
                ? forwarded.split(",")[0].trim()
                : request.getRemoteAddr();
        return new ClientInfo(
                truncate(ip, 45),
                truncate(request.getHeader("User-Agent"), 255),
                truncate(request.getHeader("X-Device-Id"), 100));
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
