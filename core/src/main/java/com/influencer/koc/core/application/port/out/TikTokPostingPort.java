package com.influencer.koc.core.application.port.out;

import java.util.List;

/** TikTok Content Posting API; only application services may supply decrypted tokens. */
public interface TikTokPostingPort {
    /** Provider initialization was never sent or was explicitly rejected. */
    final class NotSubmitted extends IllegalStateException {
        public NotSubmitted(String message) {
            super(message);
        }
    }

    record CreatorInfo(String username, String nickname, String avatarUrl, List<String> privacyOptions,
                       boolean commentDisabled, boolean duetDisabled, boolean stitchDisabled,
                       int maxVideoDurationSeconds) { }

    record PostingStatus(String status, String failReason, List<String> publicPostIds) { }

    record PostSettings(String caption, String privacy, boolean allowComments, boolean allowDuet,
                        boolean allowStitch, boolean commercialDisclosure, boolean ownBrand,
                        boolean brandedContent, boolean consent, boolean aiGenerated) { }

    record DirectPostRequest(PostSettings settings, String mediaUrl, boolean photo, Integer durationSeconds) { }

    CreatorInfo getCreatorInfo(String accessToken);

    PostingStatus getStatus(String accessToken, String publishId);

    /** Called only after the owning KOC and approved media have been verified. */
    String initDirectPost(String accessToken, DirectPostRequest request);
}
