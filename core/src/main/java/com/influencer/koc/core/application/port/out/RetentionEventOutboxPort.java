package com.influencer.koc.core.application.port.out;

import java.time.Instant;
import java.util.UUID;

public interface RetentionEventOutboxPort {
    void profileDeleted(UUID kocId, Instant occurredAt);

    RetentionEventOutboxPort NO_OP = (kocId, occurredAt) -> { };
}
