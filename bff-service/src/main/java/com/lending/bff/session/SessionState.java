package com.lending.bff.session;

/** Cached answer of Auth's introspect: is the session still active, and whose is it. */
public record SessionState(boolean active, String userId, String mobile) {
}
