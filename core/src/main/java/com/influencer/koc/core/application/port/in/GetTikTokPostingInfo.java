package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.application.port.out.TikTokPostingPort.CreatorInfo;
import java.util.UUID;

public interface GetTikTokPostingInfo {
    CreatorInfo getCreatorInfo(UUID kocId, UUID accountId);
}
