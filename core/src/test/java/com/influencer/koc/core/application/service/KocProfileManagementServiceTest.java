package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.KocSearchCriteria;
import com.influencer.koc.core.application.port.in.PageResult;
import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.domain.model.KocProfile;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class KocProfileManagementServiceTest {
    @Test
    void deleteGhiOutboxCungMocThoiGian() {
        UUID kocId = UUID.randomUUID();
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        FakeRepository repository = new FakeRepository(kocId);
        UUID[] emittedKoc = new UUID[1];
        Instant[] emittedAt = new Instant[1];
        KocProfileManagementService service = new KocProfileManagementService(repository,
                log -> { }, Clock.fixed(now, ZoneOffset.UTC), (id, at) -> {
                    emittedKoc[0] = id;
                    emittedAt[0] = at;
                });

        service.delete(kocId);

        assertThat(repository.deleted).isEqualTo(kocId);
        assertThat(emittedKoc[0]).isEqualTo(kocId);
        assertThat(emittedAt[0]).isEqualTo(now);
    }

    private static final class FakeRepository implements KocProfileRepositoryPort {
        private final UUID existing;
        private UUID deleted;

        private FakeRepository(UUID existing) { this.existing = existing; }
        @Override public KocProfile save(KocProfile profile) { return profile; }
        @Override public Optional<KocProfile> findById(UUID id) { return Optional.empty(); }
        @Override public Optional<KocProfile> findByUserId(UUID userId) { return Optional.empty(); }
        @Override public boolean existsByUserId(UUID userId) { return false; }
        @Override public boolean existsById(UUID id) { return existing.equals(id); }
        @Override public void deleteById(UUID id) { deleted = id; }
        @Override public PageResult<KocProfile> search(KocSearchCriteria criteria, Set<UUID> kocIds,
                                                       int page, int size) { return null; }
    }
}
