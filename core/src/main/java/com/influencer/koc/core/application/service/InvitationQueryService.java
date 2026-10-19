package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.GetInvitationQuery;
import com.influencer.koc.core.domain.exception.InvitationNotFoundException;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MOCK invitation store — invitation thật thuộc campaign-service (chưa làm).
 * Dữ liệu giả theo yêu cầu demo: KOC xem → xác nhận kiến thức sản phẩm →
 * accept. Trạng thái giữ trong RAM (reset khi restart service).
 */
public class InvitationQueryService implements GetInvitationQuery {

    static final String STATUS_PENDING = "PENDING";
    static final String STATUS_ACCEPTED = "ACCEPTED";
    static final String STATUS_REJECTED = "REJECTED";
    /** System tự chuyển khi quá responseDeadline (BR-2.2). */
    static final String STATUS_EXPIRED = "EXPIRED";
    /** Business chủ động huỷ (FR-06). */
    static final String STATUS_CANCELLED = "CANCELLED";

    /** Invitation mutable — service này + InvitationResponseService cùng package sửa state. */
    static final class MockInvitation {
        final UUID id;
        final UUID kocId;
        /** null = invitation seed demo (không thuộc business nào). */
        final UUID businessId;
        final UUID campaignId;
        final String campaignName;
        final String businessName;
        final String productName;
        final String productDescription;
        final java.time.Instant sentAt;
        final java.time.Instant responseDeadline;
        volatile String status;
        volatile boolean knowledgeConfirmed;
        volatile java.time.Instant respondedAt;

        MockInvitation(UUID kocId, UUID businessId, UUID campaignId,
                       String campaignName, String businessName,
                       String productName, String productDescription,
                       String status, boolean knowledgeConfirmed,
                       java.time.Instant sentAt, java.time.Instant responseDeadline,
                       java.time.Instant respondedAt) {
            this.id = UUID.randomUUID();
            this.kocId = kocId;
            this.businessId = businessId;
            this.campaignId = campaignId;
            this.campaignName = campaignName;
            this.businessName = businessName;
            this.productName = productName;
            this.productDescription = productDescription;
            this.status = status;
            this.knowledgeConfirmed = knowledgeConfirmed;
            this.sentAt = sentAt;
            this.responseDeadline = responseDeadline;
            this.respondedAt = respondedAt;
        }

        InvitationView toView() {
            return new InvitationView(id, campaignId, campaignName, businessId, businessName,
                    productName, productDescription, knowledgeConfirmed, status,
                    sentAt, responseDeadline, respondedAt);
        }
    }

    private final Clock clock;
    /** Dùng để đối chiếu userId (JWT) -> kocProfileId khi KOC tra cứu invitation. */
    private final com.influencer.koc.core.application.port.out.KocProfileRepositoryPort kocProfiles;
    /** invitationId -> invitation (tra cứu cho accept/reject/confirm). */
    private final Map<UUID, MockInvitation> store = new ConcurrentHashMap<>();
    /** kocId -> invitationId (giữ thứ tự cho list). */
    private final Map<UUID, List<UUID>> byKoc = new ConcurrentHashMap<>();
    /** businessId -> invitationId (FR-06: Business theo dõi lời mời đã gửi). */
    private final Map<UUID, List<UUID>> byBusiness = new ConcurrentHashMap<>();

    public InvitationQueryService(Clock clock,
                                  com.influencer.koc.core.application.port.out.KocProfileRepositoryPort kocProfiles) {
        this.clock = clock;
        this.kocProfiles = kocProfiles;
    }

    /**
     * KOC gọi API bằng userId (JWT sub) nhưng invitation được Business gửi theo
     * kocProfileId → phải đổi trước khi tra cứu. Không có hồ sơ (hoặc đã xóa)
     * thì giữ nguyên để seed demo cũ vẫn chạy.
     */
    private UUID resolveKocId(UUID userId) {
        if (userId == null) {
            return null;
        }
        return kocProfiles.findByUserId(userId)
                .map(com.influencer.koc.core.domain.model.KocProfile::getId)
                .orElse(userId);
    }

    @Override
    public List<InvitationView> list(UUID userId, int page, int size) {
        UUID kocId = resolveKocId(userId);
        return toViews(pageByIds(seedIfNeeded(kocId), page, size));
    }

    /** FR-06 — Business xem các lời mời mình đã gửi (không seed). */
    @Override
    public List<InvitationView> listByBusiness(UUID businessId, int page, int size) {
        List<UUID> ids = businessId == null ? null : byBusiness.get(businessId);
        if (ids == null) {
            return List.of();
        }
        return toViews(pageByIds(ids, page, size));
    }

    @Override
    public InvitationView getById(UUID userId, UUID invitationId) {
        return requireOwned(userId, invitationId).toView();
    }

    /** Tra cứu + kiểm tra quyền sở hữu — không thấy / không thuộc gọi → 404. */
    MockInvitation requireOwned(UUID userId, UUID invitationId) {
        UUID kocId = resolveKocId(userId);
        MockInvitation invitation = invitationId == null ? null : store.get(invitationId);
        if (invitation == null || !invitation.kocId.equals(kocId)) {
            throw new InvitationNotFoundException("Không tìm thấy invitation");
        }
        return invitation;
    }

    /** Tra cứu theo chủ Business — invitation khác business / seed demo → 404. */
    MockInvitation requireOwnedByBusiness(UUID businessId, UUID invitationId) {
        MockInvitation invitation = invitationId == null ? null : store.get(invitationId);
        if (invitation == null || invitation.businessId == null
                || !invitation.businessId.equals(businessId)) {
            throw new InvitationNotFoundException("Không tìm thấy invitation");
        }
        return invitation;
    }

    /** Tạo invitation thật (Business gửi) và index theo cả kocId lẫn businessId. */
    MockInvitation create(UUID kocId, UUID businessId, UUID campaignId,
                          String campaignName, String businessName,
                          String productName, String productDescription,
                          java.time.Instant sentAt, java.time.Instant responseDeadline) {
        MockInvitation invitation = new MockInvitation(
                kocId, businessId, campaignId, campaignName, businessName,
                productName, productDescription, STATUS_PENDING, false,
                sentAt, responseDeadline, null);
        store.put(invitation.id, invitation);
        byKoc.computeIfAbsent(kocId, k -> java.util.Collections.synchronizedList(new ArrayList<>()))
                .add(invitation.id);
        byBusiness.computeIfAbsent(businessId, b -> java.util.Collections.synchronizedList(new ArrayList<>()))
                .add(invitation.id);
        return invitation;
    }

    /**
     * FR-06 — System: tự chuyển PENDING → EXPIRED khi quá responseDeadline (BR-2.2).
     * Gọi định kỳ bởi scheduler ở apps layer (core không phụ thuộc Spring).
     */
    public int expireOverdueInvitations() {
        java.time.Instant now = clock.instant();
        int expired = 0;
        for (MockInvitation invitation : store.values()) {
            if (STATUS_PENDING.equals(invitation.status)
                    && invitation.responseDeadline != null
                    && now.isAfter(invitation.responseDeadline)) {
                invitation.status = STATUS_EXPIRED;
                expired++;
            }
        }
        return expired;
    }

    private List<InvitationView> toViews(List<UUID> ids) {
        List<InvitationView> views = new ArrayList<>(ids.size());
        for (UUID id : ids) {
            MockInvitation invitation = store.get(id);
            if (invitation != null) {
                views.add(invitation.toView());
            }
        }
        return List.copyOf(views);
    }

    private static List<UUID> pageByIds(List<UUID> ids, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        int from = safePage * safeSize;
        if (ids == null || from >= ids.size()) {
            return List.of();
        }
        return List.copyOf(ids.subList(from, Math.min(from + safeSize, ids.size())));
    }

    /** Tạo 2 invitation giả cho KOC khi lần đầu gọi (chỉ 1 lần / user). */
    private List<UUID> seedIfNeeded(UUID kocId) {
        List<UUID> ids = byKoc.get(kocId);
        if (ids != null) {
            return ids;
        }
        synchronized (this) {
            ids = byKoc.get(kocId);
            if (ids != null) {
                return ids;
            }
            java.time.Instant now = clock.instant();
            MockInvitation pending = new MockInvitation(
                    kocId, null, null,
                    "Thực phẩm chức năng Detox Mùa 2",
                    "Công ty TNHH Sức Khỏe Vàng",
                    "Viên uống thiên nhiên Detox",
                    "Thực phẩm chức năng hỗ trợ thải độc gan, chiết xuất từ sữa ong chúa và "
                            + "atiso. Đã được Cục An toàn thực phẩm cấp phép lưu hành (số 12345/ATTP).",
                    STATUS_PENDING, false,
                    now.minus(Duration.ofDays(1)), now.plus(Duration.ofDays(6)), null);
            MockInvitation answered = new MockInvitation(
                    kocId, null, null,
                    "Trà thảo mộc Xanh An",
                    "Công ty TNHH Sức Khỏe Vàng",
                    "Trà thảo mộc Xanh An",
                    "Trà túi lọc thảo mộc 100% tự nhiên, không chất bảo quản — "
                            + "đủ điều kiện quảng bá theo giấy chứng nhận ATTP số 67890/ATTP.",
                    STATUS_ACCEPTED, true,
                    now.minus(Duration.ofDays(10)), now.minus(Duration.ofDays(3)),
                    now.minus(Duration.ofDays(8)));
            store.put(pending.id, pending);
            store.put(answered.id, answered);
            List<UUID> created = new ArrayList<>(List.of(pending.id, answered.id));
            byKoc.put(kocId, created);
            return created;
        }
    }
}
