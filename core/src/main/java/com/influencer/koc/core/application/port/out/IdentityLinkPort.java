package com.influencer.koc.core.application.port.out;

import java.util.UUID;

/**
 * Gắn koc_profile_id vào user ở identity-service ngay sau khi KOC tạo hồ sơ (FC6 Profile),
 * để JWT của KOC có claim koc_profile_id (campaign-service dùng để nhận lời mời).
 */
public interface IdentityLinkPort {

    /** @throws com.influencer.koc.core.domain.exception.IdentityLinkException khi identity từ chối / không gọi được */
    void linkKocProfile(UUID userId, UUID kocProfileId);

    /** Test / chạy local không có identity. */
    IdentityLinkPort NO_OP = (userId, kocProfileId) -> { };
}
