package com.influencer.koc.api.web.dto;

import com.influencer.koc.core.domain.util.TaxIdentifiers;
import jakarta.validation.constraints.Pattern;

/**
 * Upsert hồ sơ thuế — null/blank = giữ nguyên.
 * taxCode/idNumber được trim trước khi kiểm định dạng (blank → null).
 */
public record TaxProfileRequest(
        @Pattern(regexp = TaxIdentifiers.TAX_CODE_REGEX, message = TaxIdentifiers.TAX_CODE_MESSAGE)
        String taxCode,
        @Pattern(regexp = TaxIdentifiers.ID_NUMBER_REGEX, message = TaxIdentifiers.ID_NUMBER_MESSAGE)
        String idNumber,
        Boolean taxResident) {

    public TaxProfileRequest {
        taxCode = TaxIdentifiers.normalize(taxCode);
        idNumber = TaxIdentifiers.normalize(idNumber);
    }
}
