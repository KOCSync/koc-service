package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.domain.model.PayoutAccount;

import java.util.Optional;
import java.util.UUID;

/** Tài khoản ngân hàng nhận thù lao của KOC. */
public interface ManagePayoutAccountUseCase {

    PayoutAccount upsertMine(UUID kocId, UpsertCommand command);

    Optional<PayoutAccount> findByKocId(UUID kocId);

    record UpsertCommand(String bankBin, String accountNumber, String accountHolderName) {
    }
}
