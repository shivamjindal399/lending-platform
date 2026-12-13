package com.lending.customer.customer;

import com.lending.customer.crypto.EncryptedLocalDateConverter;
import com.lending.customer.crypto.EncryptedStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "customers")
public class Customer {

    @Id
    private String id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private String userId;

    @Column(nullable = false)
    private String mobile;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Convert(converter = EncryptedLocalDateConverter.class)
    @Column(name = "dob_encrypted", nullable = false)
    private LocalDate dob;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Gender gender;

    @Column(nullable = false)
    private String email;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "pan_encrypted", nullable = false)
    private String pan;

    @Column(name = "pan_hash", nullable = false)
    private String panHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CustomerStatus status;

    @Column(name = "kyc_verified_at")
    private Instant kycVerifiedAt;

    /** Hibernate adds "where version = ?" to every update and fails if someone else changed the row. */
    @Version
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Customer() {
    }

    public Customer(String id, String userId, String mobile, String fullName, LocalDate dob, Gender gender,
                    String email, String pan, String panHash, Instant now) {
        this.id = id;
        this.userId = userId;
        this.mobile = mobile;
        this.fullName = fullName;
        this.dob = dob;
        this.gender = gender;
        this.email = email;
        this.pan = pan;
        this.panHash = panHash;
        this.status = CustomerStatus.REGISTERED;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void changeFullName(String value, Instant now) { this.fullName = value; touch(now); }
    public void changeDob(LocalDate value, Instant now) { this.dob = value; touch(now); }
    public void changeGender(Gender value, Instant now) { this.gender = value; touch(now); }
    public void changeEmail(String value, Instant now) { this.email = value; touch(now); }

    public void changePan(String value, String hash, Instant now) {
        this.pan = value;
        this.panHash = hash;
        touch(now);
    }

    /** The only way status changes; callers must check {@link CustomerStatus#canMoveTo} first. */
    public void moveTo(CustomerStatus target, Instant now) {
        this.status = target;
        if (target == CustomerStatus.KYC_VERIFIED) {
            this.kycVerifiedAt = now;
        }
        touch(now);
    }

    /** Addresses live in their own table; touching the customer row bumps its version too. */
    public void addressChanged(Instant now) {
        touch(now);
    }

    private void touch(Instant now) {
        this.updatedAt = now;
    }

    public String getId() { return id; }
    public String getUserId() { return userId; }
    public String getMobile() { return mobile; }
    public String getFullName() { return fullName; }
    public LocalDate getDob() { return dob; }
    public Gender getGender() { return gender; }
    public String getEmail() { return email; }
    public String getPan() { return pan; }
    public CustomerStatus getStatus() { return status; }
    public Instant getKycVerifiedAt() { return kycVerifiedAt; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    @Override
    public String toString() {
        return "Customer[id=" + id + ", status=" + status + "]"; // never print PII
    }
}
