package com.lending.customer.address;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** An address of one type. Replacing it deactivates the old row instead of deleting it (history kept). */
@Entity
@Table(name = "customer_addresses")
public class CustomerAddress {

    @Id
    private String id;

    @Column(name = "customer_id", nullable = false)
    private String customerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "address_type", nullable = false)
    private AddressType addressType;

    /** USER, CKYC, ... free text so a new source needs no schema change. */
    @Column(nullable = false)
    private String source;

    @Column(nullable = false)
    private String line1;

    private String line2;

    @Column(nullable = false)
    private String city;

    @Column(nullable = false)
    private String state;

    @Column(nullable = false)
    private String pincode;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CustomerAddress() {
    }

    public CustomerAddress(String id, String customerId, AddressType addressType, String source, String line1,
                           String line2, String city, String state, String pincode, Instant now) {
        this.id = id;
        this.customerId = customerId;
        this.addressType = addressType;
        this.source = source;
        this.line1 = line1;
        this.line2 = line2;
        this.city = city;
        this.state = state;
        this.pincode = pincode;
        this.active = true;
        this.createdAt = now;
    }

    public void deactivate() {
        this.active = false;
    }

    public AddressType getAddressType() { return addressType; }
    public String getSource() { return source; }
    public String getLine1() { return line1; }
    public String getLine2() { return line2; }
    public String getCity() { return city; }
    public String getState() { return state; }
    public String getPincode() { return pincode; }
}
