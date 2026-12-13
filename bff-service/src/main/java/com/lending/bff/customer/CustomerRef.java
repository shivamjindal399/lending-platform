package com.lending.bff.customer;

/** The two facts the BFF needs about a customer: who (id) and where in the lifecycle (status). */
public record CustomerRef(String customerId, String status) {
}
