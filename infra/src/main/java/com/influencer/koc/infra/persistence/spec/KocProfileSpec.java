package com.influencer.koc.infra.persistence.spec;

import com.influencer.koc.core.application.port.in.KocSearchCriteria;
import com.influencer.koc.infra.persistence.entity.KocProfileEntity;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Dịch {@link KocSearchCriteria} sang Specification — filter hồ sơ ở giai đoạn 2
 * (giai đoạn 1: prefilter kocId theo bộ lọc social, xem SocialAccountSpec).
 */
public final class KocProfileSpec {

    private KocProfileSpec() {
    }

    /**
     * @param kocIds null = không prefilter; collection (query service đã kiểm tra không rỗng)
     */
    public static Specification<KocProfileEntity> from(KocSearchCriteria criteria, Set<UUID> kocIds) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (criteria.code() != null && !criteria.code().isBlank()) {
                predicates.add(cb.equal(root.get("code"), criteria.code()));
            }

            if (kocIds != null && criteria.code() == null) {
                predicates.add(root.get("id").in(kocIds));
            }
            if (criteria.category() != null && !criteria.category().isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("category")),
                        "%" + esc(criteria.category().toLowerCase(Locale.ROOT)) + "%"));
            }
            if (criteria.location() != null && !criteria.location().isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("location")),
                        "%" + esc(criteria.location().toLowerCase(Locale.ROOT)) + "%", '\\'));
            }
            if (criteria.maxBaseRate() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("baseRate"), criteria.maxBaseRate()));
            }
            if (criteria.minReputation() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("reputationScore"),
                        criteria.minReputation()));
            }
            if (criteria.demographicsKey() != null && !criteria.demographicsKey().isBlank()
                    && criteria.demographicsValue() != null && !criteria.demographicsValue().isBlank()) {
                String needle = esc(criteria.demographicsKey() + ":" + criteria.demographicsValue());
                predicates.add(cb.like(root.get("demographics"), "%" + needle + "%", '\\'));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** Escape ký tự wildcard của LIKE (% _ \). */
    static String esc(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
