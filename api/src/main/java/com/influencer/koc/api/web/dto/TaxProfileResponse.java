package com.influencer.koc.api.web.dto;

import com.influencer.koc.core.domain.model.TaxProfile;

import java.util.UUID;

/**
 * Hồ sơ thuế trả về client — bảng cũ không có timestamp.
 */
public record TaxProfileResponse(
        UUID id,
        UUID kocId,
        String taxCode,
        String idNumber,
        Boolean taxResident) {

    public static TaxProfileResponse of(TaxProfile taxProfile) {
        return new TaxProfileResponse(
                taxProfile.getId(), taxProfile.getKocId(), taxProfile.getTaxCode(),
                taxProfile.getIdNumber(), taxProfile.getTaxResident());
    }
}
