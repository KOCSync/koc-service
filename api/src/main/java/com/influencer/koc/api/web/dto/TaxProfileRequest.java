package com.influencer.koc.api.web.dto;

/** Upsert hồ sơ thuế — null/blank = giữ nguyên. */
public record TaxProfileRequest(
        String taxCode,
        String idNumber,
        Boolean taxResident) {
}
