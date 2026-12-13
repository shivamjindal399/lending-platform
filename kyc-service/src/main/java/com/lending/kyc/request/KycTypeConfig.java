package com.lending.kyc.request;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** A KYC type and its settings, as data. */
@Entity
@Table(name = "kyc_type_config")
public class KycTypeConfig {

    @Id
    @Column(name = "kyc_type")
    private String kycType;

    @Column(nullable = false)
    private String provider;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "config", nullable = false, columnDefinition = "json")
    private String configJson;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected KycTypeConfig() {
    }

    public String getKycType() { return kycType; }
    public String getProvider() { return provider; }
    public boolean isEnabled() { return enabled; }
    public String getConfigJson() { return configJson; }
}
