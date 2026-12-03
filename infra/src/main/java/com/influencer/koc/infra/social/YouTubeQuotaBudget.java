package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.YouTubePublishingPort.Failure;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;

/** One atomic budget per Google project, PT calendar day and quota bucket across all replicas/KOCs. */
@Component
public class YouTubeQuotaBudget {
    private static final ZoneId PACIFIC = ZoneId.of("America/Los_Angeles");
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final String project;
    private final boolean enabled;
    private final int uploadLimit;
    private final int readLimit;
    private final int kocLimit;
    public YouTubeQuotaBudget(JdbcTemplate jdbc, Clock clock,
            @Value("${app.youtube.publishing-enabled:false}") boolean enabled,
            @Value("${app.youtube.project-key:}") String project,
            @Value("${social.oauth.youtube.client-id:}") String clientId,
            @Value("${app.youtube.upload-daily-limit:90}") int uploadLimit,
            @Value("${app.youtube.read-daily-limit:9000}") int readLimit,
            @Value("${app.youtube.koc-upload-daily-limit:10}") int kocLimit) {
        if (uploadLimit < 1 || readLimit < 1 || kocLimit < 1) throw new IllegalArgumentException("YouTube quota limits must be positive");
        this.jdbc = jdbc; this.clock = clock; this.enabled = enabled;
        this.project = project.isBlank() ? clientId.split("-", 2)[0] : project;
        this.uploadLimit = uploadLimit; this.readLimit = readLimit;
        this.kocLimit = kocLimit;
    }
    public Instant resetAt() { return LocalDate.now(clock.withZone(PACIFIC)).plusDays(1).atStartOfDay(PACIFIC).toInstant(); }
    public boolean enabled() { return enabled; }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void takeUpload(java.util.UUID koc) {
        if (!enabled) throw new Failure("PUBLISHING_DISABLED");
        var day = LocalDate.now(clock.withZone(PACIFIC));
        reserve("UPLOAD", day);
        jdbc.update("INSERT INTO youtube_koc_upload_days(project_key,quota_day,koc_id) VALUES (?,?,?) ON CONFLICT DO NOTHING", project, day, koc);
        if (jdbc.update("UPDATE youtube_koc_upload_days SET used=used+1 WHERE project_key=? AND quota_day=? AND koc_id=? AND used < ?",
                project, day, koc, kocLimit) != 1) throw new Failure("QUOTA_ACCOUNT", day.plusDays(1).atStartOfDay(PACIFIC).toInstant());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void take(String bucket) {
        if (!enabled) {
            if ("UPLOAD".equals(bucket)) throw new Failure("PUBLISHING_DISABLED");
            return; // Existing readonly linking remains available before rollout/migration.
        }
        reserve(bucket, LocalDate.now(clock.withZone(PACIFIC)));
    }
    private void reserve(String bucket, LocalDate day) {
        jdbc.update("INSERT INTO youtube_quota_days(project_key,quota_day,bucket) VALUES (?,?,?) ON CONFLICT DO NOTHING", project, day, bucket);
        int used = jdbc.update("UPDATE youtube_quota_days SET used=used+1 WHERE project_key=? AND quota_day=? AND bucket=? AND blocked=false AND used < ?",
                project, day, bucket, "UPLOAD".equals(bucket) ? uploadLimit : readLimit);
        if (used != 1) throw new Failure("QUOTA_" + bucket, day.plusDays(1).atStartOfDay(PACIFIC).toInstant());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void block(String bucket) {
        if (enabled) jdbc.update("INSERT INTO youtube_quota_days(project_key,quota_day,bucket,blocked) VALUES (?,?,?,true) ON CONFLICT(project_key,quota_day,bucket) DO UPDATE SET blocked=true",
                project, LocalDate.now(clock.withZone(PACIFIC)), bucket);
    }
}
