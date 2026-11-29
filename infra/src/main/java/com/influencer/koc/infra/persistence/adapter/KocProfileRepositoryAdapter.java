package com.influencer.koc.infra.persistence.adapter;

import com.influencer.koc.core.application.port.in.KocSearchCriteria;
import com.influencer.koc.core.application.port.in.PageResult;
import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.domain.exception.KocProfileAlreadyExistsException;
import com.influencer.koc.core.domain.model.KocProfile;
import com.influencer.koc.infra.persistence.entity.KocProfileEntity;
import com.influencer.koc.infra.persistence.repository.KocProfileJpaRepository;
import com.influencer.koc.infra.persistence.repository.SocialAccountJpaRepository;
import com.influencer.koc.infra.persistence.repository.TaxProfileJpaRepository;
import com.influencer.koc.infra.persistence.spec.KocProfileSpec;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Adapter JPA cho hồ sơ KOC. Lưu ý: DB không có FK constraint nên
 * {@link #deleteById} tự cascade xóa social + tax trong 1 transaction.
 */
@Component
@Transactional(readOnly = true)
public class KocProfileRepositoryAdapter implements KocProfileRepositoryPort {

    private final KocProfileJpaRepository jpaRepository;
    private final SocialAccountJpaRepository socialAccountJpaRepository;
    private final TaxProfileJpaRepository taxProfileJpaRepository;
    private final com.influencer.koc.infra.persistence.repository.PayoutAccountJpaRepository payoutAccountJpaRepository;

    private final EntityManager entityManager;

    public KocProfileRepositoryAdapter(KocProfileJpaRepository jpaRepository,
                                       SocialAccountJpaRepository socialAccountJpaRepository,
                                       TaxProfileJpaRepository taxProfileJpaRepository,
                                       com.influencer.koc.infra.persistence.repository.PayoutAccountJpaRepository
                                               payoutAccountJpaRepository,
                                       EntityManager entityManager) {
        this.entityManager = entityManager;
        this.jpaRepository = jpaRepository;
        this.socialAccountJpaRepository = socialAccountJpaRepository;
        this.taxProfileJpaRepository = taxProfileJpaRepository;
        this.payoutAccountJpaRepository = payoutAccountJpaRepository;
    }

    @Override
    @Transactional
    public KocProfile save(KocProfile profile) {
        KocProfileEntity entity = jpaRepository.findById(profile.getId())
                .map(existing -> {
                    existing.apply(profile);
                    return existing;
                })
                .orElseGet(() -> KocProfileEntity.from(profile));
        try {
            // saveAndFlush để unique violation (user_id) nảy ngay trong try-catch.
            return jpaRepository.saveAndFlush(entity).toDomain();
        } catch (DataIntegrityViolationException ex) {
            // Chỉ lỗi TRÙNG user_id (tạo song song) mới là "đã có hồ sơ"; lỗi dữ liệu khác khi
            // cập nhật (chuỗi quá dài, ...) ném tiếp → 422, không báo nhầm 409.
            if (UniqueViolation.is(ex)) {
                throw new KocProfileAlreadyExistsException();
            }
            throw ex;
        }
    }

    @Override
    public Optional<KocProfile> findById(UUID id) {
        return jpaRepository.findById(id).map(KocProfileEntity::toDomain);
    }

    @Override
    public Optional<String> findCodeById(UUID id) {
        return jpaRepository.findCodeById(id);
    }

    @Override
    public Optional<KocProfile> findByUserId(UUID userId) {
        return Optional.ofNullable(jpaRepository.findByUserId(userId)).map(KocProfileEntity::toDomain);
    }

    @Override
    public Optional<KocProfile> findByCode(String code) {
        return jpaRepository.findByCode(code).map(KocProfileEntity::toDomain);
    }

    @Override
    public boolean existsByUserId(UUID userId) {
        return jpaRepository.existsByUserId(userId);
    }

    @Override
    public boolean existsByCode(String code) {
        return jpaRepository.existsByCode(code);
    }

    @Override
    public boolean existsById(UUID id) {
        return jpaRepository.existsById(id);
    }

    @Override
    @Transactional
    public void deleteById(UUID id) {
        socialAccountJpaRepository.deleteByKocId(id);
        taxProfileJpaRepository.deleteByKocId(id);
        payoutAccountJpaRepository.deleteByKocId(id);
        jpaRepository.deleteById(id);
    }

    @Override
    public PageResult<KocProfile> search(KocSearchCriteria criteria, Set<UUID> kocIds,
                                         int page, int size) {
        if (kocIds != null && kocIds.isEmpty()) {
            return PageResult.empty(page, size);
        }
        Specification<KocProfileEntity> spec = KocProfileSpec.from(criteria, kocIds);
        var result = jpaRepository.findAll(spec, PageRequest.of(page, size));
        List<KocProfile> content = result.getContent().stream().map(KocProfileEntity::toDomain).toList();
        return new PageResult<>(content, page, size, result.getTotalElements());
    }

    @Override
    public List<KocProfile> random(KocSearchCriteria criteria, Set<UUID> kocIds, int limit) {
        if (kocIds != null && kocIds.isEmpty()) {
            return List.of();
        }
        // Cùng Specification với search, chỉ thêm ORDER BY random() LIMIT n (Postgres top-N heapsort).
        Specification<KocProfileEntity> spec = KocProfileSpec.from(criteria, kocIds);
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<KocProfileEntity> query = cb.createQuery(KocProfileEntity.class);
        Root<KocProfileEntity> root = query.from(KocProfileEntity.class);
        query.select(root)
                .where(spec.toPredicate(root, query, cb))
                .orderBy(cb.asc(cb.function("random", Double.class)));
        return entityManager.createQuery(query)
                .setMaxResults(limit)
                .getResultList()
                .stream()
                .map(KocProfileEntity::toDomain)
                .toList();
    }
}
