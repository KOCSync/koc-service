package com.influencer.koc.core.domain.model;

import com.influencer.koc.core.domain.exception.BadRequestException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A5 — Lô hàng mẫu gửi cho KOC kèm nghĩa vụ đăng bài trong chiến dịch.
 * businessId/campaignId lấy từ business khi tạo chiến dịch (không phụ thuộc
 * campaign-service). publishDeadline = receivedAt + campaignDurationDays.
 */
public class SampleDelivery {

    private final UUID id;
    private final UUID kocId;
    private final UUID businessId;
    private final UUID campaignId;
    private final String productName;
    private final int requiredPosts;
    private final int campaignDurationDays;
    private final LocalDateTime sentAt;
    private LocalDateTime receivedAt;
    private LocalDateTime publishDeadline;
    private int completedPosts;
    private SampleDeliveryStatus status;
    private final List<String> postUrls = new ArrayList<>();
    private final LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    private SampleDelivery(UUID id, UUID kocId, UUID businessId, UUID campaignId,
                           String productName, int requiredPosts, int campaignDurationDays,
                           LocalDateTime sentAt, LocalDateTime receivedAt,
                           LocalDateTime publishDeadline, int completedPosts,
                           SampleDeliveryStatus status, List<String> postUrls,
                           LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.kocId = kocId;
        this.businessId = businessId;
        this.campaignId = campaignId;
        this.productName = productName;
        this.requiredPosts = requiredPosts;
        this.campaignDurationDays = campaignDurationDays;
        this.sentAt = sentAt;
        this.receivedAt = receivedAt;
        this.publishDeadline = publishDeadline;
        this.completedPosts = completedPosts;
        this.status = status;
        if (postUrls != null) {
            this.postUrls.addAll(postUrls);
        }
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static SampleDelivery create(UUID kocId, UUID businessId, UUID campaignId,
                                        String productName, int requiredPosts,
                                        int campaignDurationDays, LocalDateTime now) {
        if (kocId == null || campaignId == null) {
            throw new BadRequestException("Thiếu kocId hoặc campaignId");
        }
        if (productName == null || productName.isBlank()) {
            throw new BadRequestException("productName không được để trống");
        }
        if (requiredPosts < 1) {
            throw new BadRequestException("requiredPosts phải từ 1");
        }
        if (campaignDurationDays < 1) {
            throw new BadRequestException("campaignDurationDays phải từ 1 ngày");
        }
        return new SampleDelivery(UUID.randomUUID(), kocId, businessId, campaignId,
                productName.trim(), requiredPosts, campaignDurationDays,
                now, null, null, 0, SampleDeliveryStatus.AWAITING_CONFIRMATION,
                List.of(), now, now);
    }

    /** KOC xác nhận đã nhận hàng — bắt đầu tính thời gian chiến dịch. */
    public void receive(LocalDateTime now) {
        if (status != SampleDeliveryStatus.AWAITING_CONFIRMATION) {
            throw new BadRequestException("Lô hàng không ở trạng thái chờ xác nhận nhận");
        }
        this.receivedAt = now;
        this.publishDeadline = now.plusDays(campaignDurationDays);
        this.status = SampleDeliveryStatus.IN_PROGRESS;
        this.updatedAt = now;
    }

    /** KOC báo đã đăng bài — chặn quá hạn, trùng URL; đủ bài -> FULFILLED. */
    public void reportPost(String postUrl, LocalDateTime now) {
        if (status != SampleDeliveryStatus.IN_PROGRESS) {
            throw new BadRequestException("Lô hàng chưa được xác nhận nhận hoặc đã kết thúc");
        }
        if (postUrl == null || postUrl.isBlank()) {
            throw new BadRequestException("postUrl không được để trống");
        }
        String url = postUrl.trim();
        if (now.isAfter(publishDeadline)) {
            throw new BadRequestException("Đã hết thời hạn đăng bài của chiến dịch");
        }
        if (postUrls.contains(url)) {
            throw new BadRequestException("Bài đăng này đã được báo rồi");
        }
        postUrls.add(url);
        completedPosts = postUrls.size();
        if (completedPosts >= requiredPosts) {
            status = SampleDeliveryStatus.FULFILLED;
        }
        this.updatedAt = now;
    }

    /** Scheduler gọi khi quá publishDeadline mà chưa đủ bài -> BREACHED. */
    public boolean markBreached(LocalDateTime now) {
        if (status == SampleDeliveryStatus.IN_PROGRESS
                && publishDeadline != null
                && now.isAfter(publishDeadline)
                && completedPosts < requiredPosts) {
            status = SampleDeliveryStatus.BREACHED;
            updatedAt = now;
            return true;
        }
        return false;
    }

    /** Adapter nạp từ DB. */
    public static SampleDelivery restore(UUID id, UUID kocId, UUID businessId, UUID campaignId,
                                         String productName, int requiredPosts,
                                         int campaignDurationDays, LocalDateTime sentAt,
                                         LocalDateTime receivedAt, LocalDateTime publishDeadline,
                                         int completedPosts, SampleDeliveryStatus status,
                                         List<String> postUrls, LocalDateTime createdAt,
                                         LocalDateTime updatedAt) {
        return new SampleDelivery(id, kocId, businessId, campaignId, productName,
                requiredPosts, campaignDurationDays, sentAt, receivedAt, publishDeadline,
                completedPosts, status, postUrls, createdAt, updatedAt);
    }

    public UUID getId() {
        return id;
    }

    public UUID getKocId() {
        return kocId;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public UUID getCampaignId() {
        return campaignId;
    }

    public String getProductName() {
        return productName;
    }

    public int getRequiredPosts() {
        return requiredPosts;
    }

    public int getCampaignDurationDays() {
        return campaignDurationDays;
    }

    public LocalDateTime getSentAt() {
        return sentAt;
    }

    public LocalDateTime getReceivedAt() {
        return receivedAt;
    }

    public LocalDateTime getPublishDeadline() {
        return publishDeadline;
    }

    public int getCompletedPosts() {
        return completedPosts;
    }

    public SampleDeliveryStatus getStatus() {
        return status;
    }

    public List<String> getPostUrls() {
        return List.copyOf(postUrls);
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
