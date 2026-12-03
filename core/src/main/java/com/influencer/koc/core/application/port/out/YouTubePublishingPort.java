package com.influencer.koc.core.application.port.out;

import java.time.Instant;

public interface YouTubePublishingPort {
    void requireEnabled();
    record Settings(String title, String description, String privacy, boolean madeForKids,
                    boolean paidPromotion, boolean consent) { }
    record Progress(long offset, String videoId) { }
    record Video(String videoId, String processing, String privacy) { }
    record AnalyticsDay(String day, long views, double minutesWatched, double averageViewDuration, long shares) { }
    String initiate(java.util.UUID kocId, String token, Settings settings, long size);
    Progress probe(String token, String sessionUrl, long size);
    Progress upload(String token, String sessionUrl, long size, long offset, byte[] bytes);
    Video status(String token, String videoId, String channelId);
    java.util.List<AnalyticsDay> analytics(String token, String videoId, String start, String end);

    final class Failure extends RuntimeException {
        private final String code;
        private final Instant retryAt;
        public Failure(String code) { this(code, null); }
        public Failure(String code, Instant retryAt) {
            super(code); this.code = code; this.retryAt = retryAt;
        }
        public String code() { return code; }
        public Instant retryAt() { return retryAt; }
    }
}
