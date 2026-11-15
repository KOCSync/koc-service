package com.influencer.koc.infra.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "oauth_states")
public class OAuthStateEntity {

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