package com.influencer.koc.api.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Bước 10 — Business duyệt bản nháp:
 * APPROVED -> KOC được đăng bài; CHANGES_REQUESTED -> quay lại bước 9.
 */
public record ReviewDraftRequest(
        @NotBlank(message = "decision không được để trống")
        @Pattern(regexp = "APPROVED|CHANGES_REQUESTED",
                message = "decision phải là APPROVED hoặc CHANGES_REQUESTED")
        String decision,
        @Size(max = 1000) String notes) {
}
