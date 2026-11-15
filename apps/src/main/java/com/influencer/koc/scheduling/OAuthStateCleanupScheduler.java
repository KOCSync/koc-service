package com.influencer.koc.scheduling;

import com.influencer.koc.infra.persistence.repository.OAuthStateJpaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Don dinh ky row oauth_states het han. Cron 1h/lan.
 */
@Component
public class OAuthStateCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(OAuthStateCleanupScheduler.class);

    private final OAuthStateJpaRepository repository;

    public OAuthStateCleanupScheduler(OAuthStateJpaRepository repository) {
        this.repository = repository;
    }

    @Transactional
    @Scheduled(fixedRate = 3600000)
    public void deleteExpiredStates() {
        int deleted = repository.deleteExpiredBefore(LocalDateTime.now(ZoneOffset.UTC));
        if (deleted > 0) {
            log.info("Cleaned {} expired OAuth state rows", deleted);
        }
    }
}