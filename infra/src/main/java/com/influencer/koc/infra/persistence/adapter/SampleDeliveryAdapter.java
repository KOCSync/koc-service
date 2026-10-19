package com.influencer.koc.infra.persistence.adapter;

import com.influencer.koc.core.application.port.out.SampleDeliveryRepositoryPort;
import com.influencer.koc.core.domain.model.SampleDelivery;
import com.influencer.koc.core.domain.model.SampleDeliveryStatus;
import com.influencer.koc.infra.persistence.entity.SampleDeliveryEntity;
import com.influencer.koc.infra.persistence.repository.SampleDeliveryJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/** Adapter JPA cho SampleDelivery (A5). */
@Component
@Transactional(readOnly = true)
public class SampleDeliveryAdapter implements SampleDeliveryRepositoryPort {

    private final SampleDeliveryJpaRepository jpaRepository;

    public SampleDeliveryAdapter(SampleDeliveryJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    @Transactional
    public SampleDelivery save(SampleDelivery delivery) {
        return toDomain(jpaRepository.save(toEntity(delivery)));
    }

    @Override
    public Optional<SampleDelivery> findById(UUID id) {
        return jpaRepository.findById(id).map(SampleDeliveryAdapter::toDomain);
    }

    @Override
    public List<SampleDelivery> findByKocId(UUID kocId) {
        return jpaRepository.findByKocIdOrderBySentAtDesc(kocId).stream()
                .map(SampleDeliveryAdapter::toDomain)
                .toList();
    }

    @Override
    public List<SampleDelivery> findByBusinessId(UUID businessId) {
        return jpaRepository.findByBusinessIdOrderBySentAtDesc(businessId).stream()
                .map(SampleDeliveryAdapter::toDomain)
                .toList();
    }

    @Override
    public List<SampleDelivery> findAll() {
        return jpaRepository.findAll().stream()
                .map(SampleDeliveryAdapter::toDomain)
                .toList();
    }

    @Override
    public List<SampleDelivery> findByStatus(SampleDeliveryStatus status) {
        return jpaRepository.findByStatusOrderBySentAtDesc(status).stream()
                .map(SampleDeliveryAdapter::toDomain)
                .toList();
    }

    @Override
    public List<SampleDelivery> findInProgressOverdue(LocalDateTime now) {
        return jpaRepository.findOverdue(
                List.of(SampleDeliveryStatus.IN_PROGRESS,
                        SampleDeliveryStatus.DRAFT_SUBMITTED,
                        SampleDeliveryStatus.DRAFT_CHANGES_REQUESTED,
                        SampleDeliveryStatus.READY_TO_PUBLISH),
                now).stream()
                .map(SampleDeliveryAdapter::toDomain)
                .toList();
    }

    private SampleDeliveryEntity toEntity(SampleDelivery domain) {
        SampleDeliveryEntity entity = new SampleDeliveryEntity();
        entity.setId(domain.getId());
        entity.setKocId(domain.getKocId());
        entity.setBusinessId(domain.getBusinessId());
        entity.setCampaignId(domain.getCampaignId());
        entity.setProductName(domain.getProductName());
        entity.setRequiredPosts(domain.getRequiredPosts());
        entity.setCampaignDurationDays(domain.getCampaignDurationDays());
        entity.setSentAt(domain.getSentAt());
        entity.setReceivedAt(domain.getReceivedAt());
        entity.setPublishDeadline(domain.getPublishDeadline());
        entity.setCompletedPosts(domain.getCompletedPosts());
        entity.setStatus(domain.getStatus());
        entity.setPostUrls(joinUrls(domain.getPostUrls()));
        entity.setDraftUrl(domain.getDraftUrl());
        entity.setDraftSubmittedAt(domain.getDraftSubmittedAt());
        entity.setDraftReviewedAt(domain.getDraftReviewedAt());
        entity.setDraftReviewNotes(domain.getDraftReviewNotes());
        entity.setCreatedAt(domain.getCreatedAt());
        entity.setUpdatedAt(domain.getUpdatedAt());
        return entity;
    }

    private static SampleDelivery toDomain(SampleDeliveryEntity entity) {
        return SampleDelivery.restore(
                entity.getId(), entity.getKocId(), entity.getBusinessId(),
                entity.getCampaignId(), entity.getProductName(),
                entity.getRequiredPosts(), entity.getCampaignDurationDays(),
                entity.getSentAt(), entity.getReceivedAt(), entity.getPublishDeadline(),
                entity.getCompletedPosts(), entity.getStatus(),
                splitUrls(entity.getPostUrls()),
                entity.getCreatedAt(), entity.getUpdatedAt(),
                entity.getDraftUrl(), entity.getDraftSubmittedAt(),
                entity.getDraftReviewedAt(), entity.getDraftReviewNotes());
    }

    private static String joinUrls(List<String> urls) {
        return urls.isEmpty() ? null : String.join("\n", urls);
    }

    private static List<String> splitUrls(String joined) {
        if (joined == null || joined.isBlank()) {
            return List.of();
        }
        return Arrays.stream(joined.split("\n"))
                .filter(s -> !s.isBlank())
                .collect(Collectors.toList());
    }
}
