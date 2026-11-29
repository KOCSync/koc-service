package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.KocSearchCriteria;
import com.influencer.koc.core.application.port.in.ManageKocProfileUseCase.CreateCommand;
import com.influencer.koc.core.application.port.out.RetentionEventOutboxPort;
import com.influencer.koc.core.domain.exception.IdentityLinkException;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

    @Test
    void createGanKocProfileIdVaoIdentity() {
        UUID userId = UUID.randomUUID();
        FakeRepository repository = new FakeRepository(UUID.randomUUID());
        UUID[] linked = new UUID[2];
        KocProfileManagementService service = new KocProfileManagementService(repository, log -> { },
                Clock.systemUTC(), RetentionEventOutboxPort.NO_OP, (u, p) -> {
                    linked[0] = u;
                    linked[1] = p;
                });

        KocProfile created = service.create(userId, command());

        assertThat(created.getCode()).matches("KOC[0-9]{6}");
        assertThat(created.getFullName()).isEqualTo("Linh Trần");
        assertThat(linked[0]).isEqualTo(userId);
        assertThat(linked[1]).isEqualTo(created.getId());
        assertThat(repository.deleted).isNull();
    }

    @Test
    void identityLoiThiHuyHoSoVuaTao() {
        FakeRepository repository = new FakeRepository(UUID.randomUUID());
        KocProfileManagementService service = new KocProfileManagementService(repository, log -> { },
                Clock.systemUTC(), RetentionEventOutboxPort.NO_OP, (u, p) -> {
                    throw new IdentityLinkException("identity down", null);
                });

        assertThatThrownBy(() -> service.create(UUID.randomUUID(), command()))
                .isInstanceOf(IdentityLinkException.class);
        assertThat(repository.deleted).isNotNull();
    }

    private static CreateCommand command() {
        return new CreateCommand("Linh Trần", null, null, null, null, null, null);
    }

    private static final class FakeRepository implements KocProfileRepositoryPort {
        private final UUID existing;
        private UUID deleted;

        private FakeRepository(UUID existing) { this.existing = existing; }
        @Override public KocProfile save(KocProfile profile) { return profile; }
        @Override public Optional<KocProfile> findById(UUID id) { return Optional.empty(); }
        @Override public Optional<KocProfile> findByUserId(UUID userId) { return Optional.empty(); }
        @Override public Optional<KocProfile> findByCode(String code) { return Optional.empty(); }
        @Override public boolean existsByUserId(UUID userId) { return false; }
        @Override public boolean existsByCode(String code) { return false; }
        @Override public boolean existsById(UUID id) { return existing.equals(id); }
        @Override public void deleteById(UUID id) { deleted = id; }
        @Override public PageResult<KocProfile> search(KocSearchCriteria criteria, Set<UUID> kocIds,
                                                       int page, int size) { return null; }
        @Override public java.util.List<KocProfile> random(KocSearchCriteria criteria, Set<UUID> kocIds,
                                                           int limit) { return java.util.List.of(); }
    }
}
