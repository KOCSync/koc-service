package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.domain.model.TaxProfile;

import java.util.UUID;

/** Hồ sơ thuế — upsert theo kocId. */
public interface ManageTaxProfileUseCase {

    /** Field null/blank = giữ nguyên. */
    record UpsertCommand(String taxCode, String idNumber, Boolean taxResident) {
    }

    TaxProfile upsertMine(UUID kocId, UpsertCommand command);

    TaxProfile getByKocId(UUID kocId);
}
