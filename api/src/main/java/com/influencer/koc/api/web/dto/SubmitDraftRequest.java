package com.influencer.koc.api.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Bước 9 — KOC nộp bản nháp (link tài liệu/preview). */
public record SubmitDraftRequest(
        @NotBlank(message = "draftUrl không được để trống")
        @Size(max = 1024)
        String draftUrl) {
}
