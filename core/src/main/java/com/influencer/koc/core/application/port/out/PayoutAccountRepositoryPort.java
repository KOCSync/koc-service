package com.influencer.koc.core.application.port.out;

import com.influencer.koc.core.domain.model.PayoutAccount;

import java.util.Optional;
import java.util.UUID;

/** Adapter mã hoá số tài khoản trước khi lưu; domain làm việc với plaintext. */
public interface PayoutAccountRepositoryPort {

    Optional<PayoutAccount> findByKocId(UUID kocId);

    PayoutAccount save(PayoutAccount account);
}
