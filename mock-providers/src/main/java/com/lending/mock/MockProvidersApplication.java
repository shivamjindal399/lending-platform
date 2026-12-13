package com.lending.mock;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Pretends to be the external systems we integrate with. Never deployed to production. */
@SpringBootApplication(scanBasePackages = "com.lending")
public class MockProvidersApplication {

    public static void main(String[] args) {
        SpringApplication.run(MockProvidersApplication.class, args);
    }
}
