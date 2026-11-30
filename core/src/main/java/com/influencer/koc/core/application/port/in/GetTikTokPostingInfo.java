package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.application.port.out.TikTokPostingPort.CreatorInfo;
import com.influencer.koc.core.application.port.out.TikTokPostingPort.PostingStatus;
import com.influencer.koc.core.application.port.out.TikTokPostingPort.DirectPostRequest;
import java.util.UUID;

public interface GetTikTokPostingInfo {
    CreatorInfo getCreatorInfo(UUID kocId, UUID accountId);
    PostingStatus getStatus(UUID kocId, UUID accountId, String publishId);
    /** Trusted callers must authorize the draft and durably reserve an attempt before calling. */
    String initDirectPost(UUID kocId, UUID accountId, DirectPostRequest request);
}
