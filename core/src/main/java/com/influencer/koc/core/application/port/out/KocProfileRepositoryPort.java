package com.influencer.koc.core.application.port.out;

import com.influencer.koc.core.application.port.in.KocSearchCriteria;
import com.influencer.koc.core.application.port.in.PageResult;
import com.influencer.koc.core.domain.model.KocProfile;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Outbound: lưu trữ hồ sơ KOC (adapter JPA ở infra). */
public interface KocProfileRepositoryPort {

    KocProfile save(KocProfile profile);

    Optional<KocProfile> findById(UUID id);

    default Optional<String> findCodeById(UUID id) {
        return findById(id).map(KocProfile::getCode);
    }

    Optional<KocProfile> findByUserId(UUID userId);

    Optional<KocProfile> findByCode(String code);

    boolean existsByUserId(UUID userId);

    boolean existsByCode(String code);

    boolean existsById(UUID id);

    /** Xóa hồ sơ + social accounts + tax profile (cascade trong 1 transaction). */
    void deleteById(UUID id);

    /**
     * Search hồ sơ.
     *
     * @param kocIds null = không prefilter social; rỗng = không có kết quả nào
     */
    PageResult<KocProfile> search(KocSearchCriteria criteria, Set<UUID> kocIds, int page, int size);

    /**
     * Lấy ngẫu nhiên tối đa {@code limit} hồ sơ khớp bộ lọc (ORDER BY random()).
     *
     * @param kocIds null = không prefilter social; rỗng = không có kết quả nào
     */
    List<KocProfile> random(KocSearchCriteria criteria, Set<UUID> kocIds, int limit);
}
