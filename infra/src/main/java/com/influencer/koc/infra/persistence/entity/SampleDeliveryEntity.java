package com.influencer.koc.infra.persistence.entity;

import com.influencer.koc.core.domain.model.SampleDeliveryStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

/** A5 — bảng sample_deliveries. */
@Entity
@Table(name = "sample_deliveries")
public class SampleDeliveryEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "koc_id", nullable = false)
    private UUID kocId;

    @Column(name = "business_id", nullable = false)
    private UUID businessId;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Column(name = "product_name", nullable = false)
    private String productName;

    @Column(name = "required_posts", nullable = false)
    private int requiredPosts;

    @Column(name = "campaign_duration_days", nullable = false)
    private int campaignDurationDays;

    @Column(name = "sent_at", nullable = false)
    private LocalDateTime sentAt;

    @Column(name = "received_at")
    private LocalDateTime receivedAt;

    @Column(name = "publish_deadline")
    private LocalDateTime publishDeadline;

    @Column(name = "completed_posts", nullable = false)
    private int completedPosts;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private SampleDeliveryStatus status;

    /** Danh sách postUrl đã báo, cách nhau newline. */
    @Column(name = "post_urls")
    private String postUrls;

    /** Bước 9-10 — bản nháp. */
    @Column(name = "draft_url", length = 1024)
    private String draftUrl;

    @Column(name = "draft_submitted_at")
    private LocalDateTime draftSubmittedAt;

    @Column(name = "draft_reviewed_at")
    private LocalDateTime draftReviewedAt;

    @Column(name = "draft_review_notes")
    private String draftReviewNotes;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public SampleDeliveryEntity() {
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getKocId() {
        return kocId;
    }

    public void setKocId(UUID kocId) {
        this.kocId = kocId;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public void setBusinessId(UUID businessId) {
        this.businessId = businessId;
    }

    public UUID getCampaignId() {
        return campaignId;
    }

    public void setCampaignId(UUID campaignId) {
        this.campaignId = campaignId;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public int getRequiredPosts() {
        return requiredPosts;
    }

    public void setRequiredPosts(int requiredPosts) {
        this.requiredPosts = requiredPosts;
    }

    public int getCampaignDurationDays() {
        return campaignDurationDays;
    }

    public void setCampaignDurationDays(int campaignDurationDays) {
        this.campaignDurationDays = campaignDurationDays;
    }

    public LocalDateTime getSentAt() {
        return sentAt;
    }

    public void setSentAt(LocalDateTime sentAt) {
        this.sentAt = sentAt;
    }

    public LocalDateTime getReceivedAt() {
        return receivedAt;
    }

    public void setReceivedAt(LocalDateTime receivedAt) {
        this.receivedAt = receivedAt;
    }

    public LocalDateTime getPublishDeadline() {
        return publishDeadline;
    }

    public void setPublishDeadline(LocalDateTime publishDeadline) {
        this.publishDeadline = publishDeadline;
    }

    public int getCompletedPosts() {
        return completedPosts;
    }

    public void setCompletedPosts(int completedPosts) {
        this.completedPosts = completedPosts;
    }

    public SampleDeliveryStatus getStatus() {
        return status;
    }

    public void setStatus(SampleDeliveryStatus status) {
        this.status = status;
    }

    public String getPostUrls() {
        return postUrls;
    }

    public void setPostUrls(String postUrls) {
        this.postUrls = postUrls;
    }

    public String getDraftUrl() {
        return draftUrl;
    }

    public void setDraftUrl(String draftUrl) {
        this.draftUrl = draftUrl;
    }

    public LocalDateTime getDraftSubmittedAt() {
        return draftSubmittedAt;
    }

    public void setDraftSubmittedAt(LocalDateTime draftSubmittedAt) {
        this.draftSubmittedAt = draftSubmittedAt;
    }

    public LocalDateTime getDraftReviewedAt() {
        return draftReviewedAt;
    }

    public void setDraftReviewedAt(LocalDateTime draftReviewedAt) {
        this.draftReviewedAt = draftReviewedAt;
    }

    public String getDraftReviewNotes() {
        return draftReviewNotes;
    }

    public void setDraftReviewNotes(String draftReviewNotes) {
        this.draftReviewNotes = draftReviewNotes;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
