package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.OAuthStateStorePort;
import com.influencer.koc.infra.persistence.entity.OAuthStateEntity;
import com.influencer.koc.infra.persistence.repository.OAuthStateJpaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * OAuth state store — DB-backed (bang oauth_states).
 * save() tao row moi; consume() lay row + lock (SELECT FOR UPDATE) roi DELETE
 * trong cung transaction. State duoc dung mot lan, chan replay.
 * Expired rows duoc dong bo dong dinh ky (schedule cron).
 */
@Component
public class OAuthStateService implements OAuthStateStorePort {

    private static final Logger log = LoggerFactory.getLogger(OAuthStateService.class);
    private static final int TTL_MINUTES = 10;

    private final OAuthStateJpaRepository repository;
    private final Clock clock;

    public OAuthStateService(OAuthStateJpaRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public void save(String state, UUID kocId, UUID socialAccountId, String codeVerifier) {
        Instant now = clock.instant();
        repository.save(new OAuthStateEntity(state, kocId, socialAccountId, codeVerifier,
                LocalDateTime.ofInstant(now.plusSeconds(TTL_MINUTES * 60L), ZoneOffset.UTC)));
    }

    @Override
    @Transactional
    public OAuthState consume(String state) {
        if (state == null) {
            log.warn("OAuth state consume: state=null");
            return null;
        }
        // SELECT FOR UPDATE — lock row, request thu 2 cho toi khi request 1 commit
        OAuthStateEntity entity = repository.findByStateForUpdate(state).orElse(null);
        if (entity == null) {
            log.warn("OAuth state consume: state khong ton tai ({})", state.substring(0, Math.min(8, state.length())));
            return null;
        }
        if (Instant.now().isAfter(entity.getExpiresAt().toInstant(ZoneOffset.UTC))) {
            repository.deleteByState(state);
            log.warn("OAuth state consume: state da het han ({})", state.substring(0, Math.min(8, state.length())));
            return null;
        }
        repository.deleteByState(state);
        log.info("OAuth state consumed: {}", state.substring(0, Math.min(8, state.length())));
        return new OAuthState(entity.getKocId(), entity.getSocialAccountId(), entity.getCodeVerifier());
    }
}