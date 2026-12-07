package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.GetKocProfileQuery;
import com.influencer.koc.core.application.port.in.KocSearchCriteria;
import com.influencer.koc.core.application.port.in.PageResult;
import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.model.KocProfile;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Đọc hồ sơ KOC — search 2 giai đoạn giống hệt logic cũ:
 * (1) có filter social -> tập kocId khớp (rỗng thì trả kết quả rỗng ngay),
 * (2) filter hồ sơ với tập kocId (null = không prefilter).
 */
public class KocProfileQueryService implements GetKocProfileQuery {

    private final KocProfileRepositoryPort kocProfileRepository;
    private final SocialAccountRepositoryPort socialAccountRepository;

    public KocProfileQueryService(KocProfileRepositoryPort kocProfileRepository,
                                  SocialAccountRepositoryPort socialAccountRepository) {
        this.kocProfileRepository = Objects.requireNonNull(kocProfileRepository, "kocProfileRepository");
        this.socialAccountRepository = Objects.requireNonNull(socialAccountRepository, "socialAccountRepository");
    }

    @Override
    public KocProfile getById(UUID id) {
        return kocProfileRepository.findById(id)
                .orElseThrow(() -> new KocProfileNotFoundException("KocProfile not found with id: '" + id + "'"));
    }

    @Override
    public UUID getIdByCode(String code) {
        return kocProfileRepository.findByCode(code).map(KocProfile::getId)
                .orElseThrow(() -> new KocProfileNotFoundException("Không tìm thấy KOC với mã " + code));
    }

    @Override
    public java.util.Optional<String> getCodeById(UUID id) {
        return kocProfileRepository.findCodeById(id);
    }

    @Override
    public KocProfile getMine(UUID userId) {
        return kocProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new KocProfileNotFoundException("Chưa có hồ sơ KOC — tạo trước khi dùng"));
    }

    @Override
    public PageResult<KocProfile> search(KocSearchCriteria criteria, int page, int size) {
        Set<UUID> kocIds = null;
        if (criteria.hasSocialFilter()) {
            kocIds = socialAccountRepository.findKocIdsMatching(criteria);
            if (kocIds.isEmpty()) {
                return PageResult.empty(page, size);
            }
        }
        return kocProfileRepository.search(criteria, kocIds, page, size);
    }

    /** Tối đa 50 bản ghi mỗi lần — tránh dựng response quá nặng (mỗi hồ sơ gọi kyc-service). */
    static final int MAX_RANDOM = 50;

    @Override
    public List<KocProfile> random(KocSearchCriteria criteria, int limit) {
        int size = Math.max(1, Math.min(limit, MAX_RANDOM));
        Set<UUID> kocIds = null;
        if (criteria.hasSocialFilter()) {
            kocIds = socialAccountRepository.findKocIdsMatching(criteria);
            if (kocIds.isEmpty()) {
                return List.of();
            }
        }
        return kocProfileRepository.random(criteria, kocIds, size);
    }
}
