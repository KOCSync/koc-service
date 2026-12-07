package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.domain.model.KocProfile;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Đọc hồ sơ KOC. */
public interface GetKocProfileQuery {

    KocProfile getById(UUID id);

    Optional<String> getCodeById(UUID id);

    UUID getIdByCode(String code);

    KocProfile getMine(UUID userId);

    /** Search 2 giai đoạn: prefilter social (nếu có) -> filter hồ sơ (giống logic cũ). */
    PageResult<KocProfile> search(KocSearchCriteria criteria, int page, int size);

    /** Lấy ngẫu nhiên tối đa {@code limit} hồ sơ khớp bộ lọc (cùng bộ lọc với search). */
    List<KocProfile> random(KocSearchCriteria criteria, int limit);
}
