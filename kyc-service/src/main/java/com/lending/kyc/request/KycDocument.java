package com.lending.kyc.request;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "kyc_documents")
public class KycDocument {

    @Id
    private String id;

    @Column(name = "request_id", nullable = false)
    private String requestId;

    @Column(name = "document_type", nullable = false)
    private String documentType;

    @Column(name = "storage_ref", nullable = false)
    private String storageRef;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected KycDocument() {
    }

    public KycDocument(String id, String requestId, String documentType, String storageRef, Instant createdAt) {
        this.id = id;
        this.requestId = requestId;
        this.documentType = documentType;
        this.storageRef = storageRef;
        this.createdAt = createdAt;
    }
}
