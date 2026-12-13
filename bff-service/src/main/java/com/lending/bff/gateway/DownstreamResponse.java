package com.lending.bff.gateway;

public record DownstreamResponse(int status, byte[] body, String contentType) {

    public boolean isSuccess() {
        return status >= 200 && status < 300;
    }
}
