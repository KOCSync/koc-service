package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.domain.model.PlatformType;

import java.math.BigDecimal;

/**
 * Bộ lọc search KOC — core định nghĩa, infra dịch sang Specification
 * (spring-data không được rò vào core).
 */
public record KocSearchCriteria(String code,
                                String category,
                                PlatformType platform,
                                Integer minFollowers,
                                Integer maxFollowers,
                                BigDecimal minEngagementRate,
                                String location,
                                BigDecimal maxBaseRate,
                                String demographicsKey,
                                String demographicsValue,
                                BigDecimal minReputation,
                                Boolean verifiedOnly) {

    /** Đúng điều kiện old code: có filter phía social account thì prefilter kocIds trước. */
    public boolean hasSocialFilter() {
        return platform != null || minFollowers != null || maxFollowers != null
                || minEngagementRate != null || Boolean.TRUE.equals(verifiedOnly);
    }
}
