package com.influencer.koc.core.application.port.out;

import com.influencer.koc.core.application.port.in.KocSearchCriteria;
import com.influencer.koc.core.domain.model.SocialAccount;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Outbound: lưu trữ tài khoản MXH (adapter JPA ở infra). */
public interface SocialAccountRepositoryPort {

    SocialAccount save(SocialAccount account);

    boolean markNeedsReauthIfRefreshMatches(UUID id, String refreshEncrypted);

    Optional<SocialAccount> findById(UUID id);

    List<SocialAccount> findByKocId(UUID kocId);

    List<SocialAccount> findByKocIdIn(Collection<UUID> kocIds);

    void deleteById(UUID id);

    /** Prefilter search: tập kocId có account khớp bộ lọc social. */
    Set<UUID> findKocIdsMatching(KocSearchCriteria criteria);

    /**
     * Re-verify định kỳ (A4): account đã xác minh qua OAuth và đã lưu token mã hóa
     * — scheduler quét danh sách này để cập nhật số liệu chống follow ảo.
     */
    List<SocialAccount> findReverifyTargets();
}
