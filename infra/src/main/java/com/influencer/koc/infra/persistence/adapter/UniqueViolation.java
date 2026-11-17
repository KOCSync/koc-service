package com.influencer.koc.infra.persistence.adapter;

import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;

/**
 * Phân biệt lỗi TRÙNG (Postgres SQLState 23505 unique_violation) với các lỗi dữ liệu khác
 * (chuỗi quá dài 22001, số tràn 22003, NOT NULL 23502...). Chỉ lỗi trùng mới được dịch sang 409;
 * lỗi khác ném tiếp để GlobalExceptionHandler trả 422 kèm log nguyên nhân — không báo nhầm
 * "đã tồn tại" khi người dùng chỉ đang sửa hồ sơ của chính mình.
 */
final class UniqueViolation {

    private static final String UNIQUE_VIOLATION = "23505";

    private UniqueViolation() {
    }

    static boolean is(DataIntegrityViolationException ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && UNIQUE_VIOLATION.equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }
}
