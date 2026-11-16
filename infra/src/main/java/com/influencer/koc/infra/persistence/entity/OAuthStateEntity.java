package com.influencer.koc.infra.persistence.entity;

import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "oauth_states")
@EntityListeners(AuditingEntityListener.class)
public class OAuthStateEntity {

    // ----- 4 cột audit (Spring Data JPA auditing, JpaAuditingConfig) -----
    @CreatedDate
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;
    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    @LastModifiedBy
    @Column(name = "updated_by")
    private UUID updatedBy;


    @Id
    @Column(name = "state", nullable = false)
    private String state;

    @Column(name = "koc_id", nullable = false)
    private UUID kocId;

    @Column(name = "social_account_id", nullable = false)
    private UUID socialAccountId;

    @Column(name = "code_verifier", nullable = false)
    private String codeVerifier;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    protected OAuthStateEntity() {
    }

    public OAuthStateEntity(String state, UUID kocId, UUID socialAccountId,
                            String codeVerifier, LocalDateTime expiresAt) {
        this.state = state;
        this.kocId = kocId;
        this.socialAccountId = socialAccountId;
        this.codeVerifier = codeVerifier;
        this.expiresAt = expiresAt;
    }

    public String getState() {
        return state;
    }

    public UUID getKocId() {
        return kocId;
    }

    public UUID getSocialAccountId() {
        return socialAccountId;
    }

    public String getCodeVerifier() {
        return codeVerifier;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }
}