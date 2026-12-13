package com.lending.auth.identity;

/** Result of linking a verified identity to a user. */
public record UserLink(String userId, boolean newUser) {
}
