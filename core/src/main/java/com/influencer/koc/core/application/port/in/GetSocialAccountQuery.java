package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.domain.model.SocialAccount;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Đọc tài khoản MXH (dùng cho /mine và nạp kèm hồ sơ KOC). */
public interface GetSocialAccountQuery {

    List<SocialAccount> listByKocId(UUID kocId);

    /** Nạp batch khi search (tránh N+1). */
    List<SocialAccount> listByKocIds(Collection<UUID> kocIds);
}
