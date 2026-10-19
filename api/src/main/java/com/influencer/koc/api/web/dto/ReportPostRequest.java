package com.influencer.koc.api.web.dto;

import jakarta.validation.constraints.NotBlank;

/** KOC báo 1 bài đã đăng (A5 — tính vào requiredPosts). */
public record ReportPostRequest(@NotBlank String postUrl) {
}
