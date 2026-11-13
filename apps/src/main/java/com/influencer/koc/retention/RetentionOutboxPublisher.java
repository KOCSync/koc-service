package com.influencer.koc.retention;

import com.influencer.koc.infra.persistence.repository.RetentionOutboxJpaRepository;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.concurrent.TimeUnit;

/**
 * Outbox publisher — Kafka-only, topic "retention.events" (3 partitions,
 * acks=all, idempotent producer).
 * Key Kafka = routing key cu ("koc.profile.deleted").
 * Cam ket: Kafka send() phai thanh cong (get cho ket qua) truoc khi danh dau published;
 * loi giua lo thi dung lo de giu thu tu theo aggregate. Consumer dedupe theo eventId
 * nen Kafka re-send sau failure khong gay xu ly hai lan.
 */
@Component
public class RetentionOutboxPublisher {
    public static final String KAFKA_TOPIC = "retention.events";
    private static final Logger log = LoggerFactory.getLogger(RetentionOutboxPublisher.class);

    private final RetentionOutboxJpaRepository repository;
    private final KafkaTemplate<String, String> kafka;

    public RetentionOutboxPublisher(RetentionOutboxJpaRepository repository,
                                    KafkaTemplate<String, String> kafka) {
        this.repository = repository;
        this.kafka = kafka;
    }

    @Scheduled(fixedDelayString = "${app.retention-outbox.publish-delay-ms:1000}")
    @Transactional
    public void publishPending() {
        for (var event : repository.claimPendingBatch()) {
            event.markAttempt();
            try {
                kafka.send(KAFKA_TOPIC, event.getRoutingKey(), event.getPayload())
                        .get(10, TimeUnit.SECONDS);
            } catch (InterruptedException kafkaFailure) {
                Thread.currentThread().interrupt();
                log.warn("Kafka publish bi ngat cho event {} — dung lo, thu lai chu ky sau",
                        event.getEventId(), kafkaFailure);
                return;
            } catch (Exception kafkaFailure) {
                log.warn("Kafka publish failed cho event {} — dung lo, thu lai chu ky sau",
                        event.getEventId(), kafkaFailure);
                return;
            }
            event.markPublished(Instant.now());
            repository.save(event);
        }
    }
}

@Aspect
@Component
class KocProfileDeleteTransactionBoundary {
    private final TransactionTemplate transactions;

    KocProfileDeleteTransactionBoundary(PlatformTransactionManager transactionManager) {
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Around("execution(* com.influencer.koc.core.application.service.KocProfileManagementService.delete(..))")
    public Object deleteInOneTransaction(ProceedingJoinPoint call) throws Throwable {
        try {
            return transactions.execute(status -> {
                try {
                    return call.proceed();
                } catch (Throwable failure) {
                    throw new ProceedFailure(failure);
                }
            });
        } catch (ProceedFailure failure) {
            throw failure.getCause();
        }
    }

    private static final class ProceedFailure extends RuntimeException {
        private ProceedFailure(Throwable cause) { super(cause); }
    }
}
