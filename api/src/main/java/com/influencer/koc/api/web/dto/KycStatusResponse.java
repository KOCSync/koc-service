package com.influencer.koc.api.web.dto;

/**
 * Response POST /koc-profiles/kyc/verify + GET /koc-profiles/kyc
 * (kycStatus/status là String — JSON contract giữ nguyên).
 */
public record KycStatusResponse(String kycStatus, String status, String decisionSummary) {
}
