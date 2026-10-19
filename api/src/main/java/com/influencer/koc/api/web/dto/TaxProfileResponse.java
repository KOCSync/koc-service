package com.influencer.koc.api.web.dto;

import com.influencer.koc.core.domain.model.TaxProfile;

import java.util.UUID;

/**
 * Hồ sơ thuế trả về client — mask số CCCD (A7): chỉ hiển thị 4 số đầu + 4 số cuối.
 * Bảng cũ không có timestamp.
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
                maskIdNumber(taxProfile.getIdNumber()), taxProfile.getTaxResident());
    }

    /** 079212345678 -> 0792****78; CCCD ngắn/null -> mask toàn bộ hoặc null. */
    static String maskIdNumber(String idNumber) {
        if (idNumber == null || idNumber.isBlank()) {
            return idNumber;
        }
        if (idNumber.length() <= 8) {
            return "*".repeat(idNumber.length());
        }
        return idNumber.substring(0, 4) + "****" + idNumber.substring(idNumber.length() - 2);
    }
}
