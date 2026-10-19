package com.influencer.koc.infra.persistence.spec;

import com.influencer.koc.core.application.port.in.KocSearchCriteria;
import com.influencer.koc.infra.persistence.entity.SocialAccountEntity;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * Dịch bộ lọc social sang Specification — giai đoạn 1 của search:
 * tìm tập kocId có account MXH khớp trước, rồi mới filter hồ sơ.
 */
public final class SocialAccountSpec {

    private SocialAccountSpec() {
    }

    public static Specification<SocialAccountEntity> from(KocSearchCriteria criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (criteria.platform() != null) {
                predicates.add(cb.equal(root.get("platform"), criteria.platform()));
            }
            if (criteria.minFollowers() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("followersCount"),
                        criteria.minFollowers()));
            }
            if (criteria.maxFollowers() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("followersCount"),
                        criteria.maxFollowers()));
            }
            if (criteria.minEngagementRate() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("engagementRate"),
                        criteria.minEngagementRate()));
            }
            if (Boolean.TRUE.equals(criteria.verifiedOnly())) {
                predicates.add(cb.isNotNull(root.get("verifiedAt")));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
