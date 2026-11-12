package com.influencer.koc.retention;

import com.influencer.koc.infra.persistence.entity.RetentionOutboxJpaEntity;
import com.influencer.koc.infra.persistence.repository.RetentionOutboxJpaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RetentionOutboxPublisherTest {
    private final RetentionOutboxJpaRepository repository = mock(RetentionOutboxJpaRepository.class);
    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    private final RetentionOutboxPublisher publisher =
            new RetentionOutboxPublisher(repository, kafka);

    @Test
    void kafkaLoiDungLoKhongDanhDau() {
        RetentionOutboxJpaEntity first = RetentionOutboxJpaEntity.profileDeleted(UUID.randomUUID(), Instant.now());
        RetentionOutboxJpaEntity second = RetentionOutboxJpaEntity.profileDeleted(UUID.randomUUID(), Instant.now());
        when(repository.claimPendingBatch()).thenReturn(List.of(first, second));
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenAnswer(inv -> CompletableFuture.failedFuture(new RuntimeException("kafka down")));

        publisher.publishPending();

        // kafka fail o event dau tien -> dung lo: khong save (published_at khong persist)
        verify(repository, never()).save(any());
    }

    @Test
    void kafkaOkThiDanhDauPublished() {
        RetentionOutboxJpaEntity event = RetentionOutboxJpaEntity.profileDeleted(UUID.randomUUID(), Instant.now());
        when(repository.claimPendingBatch()).thenReturn(List.of(event));
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenAnswer(inv -> CompletableFuture.completedFuture(null));

        publisher.publishPending();

        verify(kafka, times(1)).send(anyString(), anyString(), anyString());
        verify(repository, times(1)).save(any());
    }

    @Test
    void markPublishedFailLanSauGuiLai() {
        RetentionOutboxJpaEntity event = RetentionOutboxJpaEntity.profileDeleted(UUID.randomUUID(), Instant.now());
        when(repository.claimPendingBatch()).thenReturn(List.of(event)).thenReturn(List.of(event));
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenAnswer(inv -> CompletableFuture.completedFuture(null));
        // luot 1: save (persist published_at) throw — transaction rollback, event van pending
        when(repository.save(any()))
                .thenThrow(new RuntimeException("tx rollback"))
                .thenAnswer(inv -> null);

        assertThatThrownBy(() -> publisher.publishPending())
                .isInstanceOf(RuntimeException.class);
        publisher.publishPending();

        // luot 2 gui lai KAFKA cho cung eventId — consumer dedupe chan trung xu ly
        verify(kafka, times(2)).send(anyString(), anyString(), anyString());
        verify(repository, times(2)).save(any());
    }
}
