package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.OAuthStateStorePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * OAuth state store — in-memory ConcurrentHashMap.
 * State là one-time use: consume() xóa ngay sau khi validate (chặn replay).
 * TTL 24 giờ — đủ rộng cho demo; one-time use đã là protection chính.
 * Lưu kèm PKCE code_verifier cho tới khi callback.
 */
@Component
public class OAuthStateService implements OAuthStateStorePort {

    private static final Logger log = LoggerFactory.getLogger(OAuthStateService.class);

    private static final Duration TTL = Duration.ofHours(24);

    private final ConcurrentHashMap<String, StateEntry> store = new ConcurrentHashMap<>();

    @Override
    public void save(String state, UUID kocId, UUID socialAccountId, String codeVerifier) {
        store.put(state, new StateEntry(kocId, socialAccountId, codeVerifier, Instant.now()));
    }

    @Override
    public OAuthState consume(String state) {
        if (state == null) {
            log.warn("OAuth state consume: state=null");
            return null;
        }
        StateEntry entry = store.remove(state);
        if (entry == null) {
            log.warn("OAuth state consume: state không tồn tại ({}...), store đang có {} entries",
                    state.substring(0, Math.min(8, state.length())), store.size());
            return null;
        }
        if (Instant.now().isAfter(entry.createdAt().plus(TTL))) {
            log.warn("OAuth state consume: state đã hết hạn ({})", state.substring(0, Math.min(8, state.length())));
            return null;
        }
        return new OAuthState(entry.kocId(), entry.socialAccountId(), entry.codeVerifier());
    }

    private record StateEntry(UUID kocId, UUID socialAccountId, String codeVerifier, Instant createdAt) {
    }
}
