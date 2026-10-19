package com.influencer.koc.core.application.port.in;

import java.util.List;

/**
 * Kết quả phân trang thuần Java (core không biết Page của Spring Data).
 * Api layer dịch sang PageImpl để giữ nguyên JSON của GET /search cũ.
 */
public record PageResult<T>(List<T> content, int page, int size, long totalElements) {

    public static <T> PageResult<T> empty(int page, int size) {
        return new PageResult<>(List.of(), page, size, 0L);
    }

    public int totalPages() {
        if (size <= 0) {
            return 0;
        }
        return (int) Math.ceil((double) totalElements / (double) size);
    }
}
