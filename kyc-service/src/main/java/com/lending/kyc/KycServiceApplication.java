package com.lending.kyc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Scheduling drives the outbox relay and the stuck-request recovery job. */
@SpringBootApplication(scanBasePackages = "com.lending")
@ConfigurationPropertiesScan
@EnableScheduling
public class KycServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(KycServiceApplication.class, args);
    }
}
