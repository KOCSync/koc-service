package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.domain.model.KocProfile;

import java.math.BigDecimal;
import java.util.UUID;

/** CRUD hồ sơ KOC. Phép gọi endpoint quản trị nằm ở api layer (@PreAuthorize). */
public interface ManageKocProfileUseCase {

    record CreateCommand(String fullName, String bio, String category, String location,
                         BigDecimal baseRate, String demographics, String avatarUrl) {
    }

    /** Field null/blank = giữ nguyên (patch semantics). */
    record UpdateCommand(String fullName, String bio, String category, String location,
                         BigDecimal baseRate, String demographics, String avatarUrl) {
    }

    /** Tạo hồ sơ — mỗi user chỉ 1 hồ sơ (KOC_003 nếu trùng). */
    KocProfile create(UUID userId, CreateCommand command);

    /** Sửa hồ sơ của chính caller. */
    KocProfile updateMine(UUID userId, UpdateCommand command);

    /** Xóa hồ sơ + account MXH + hồ sơ thuế liên quan. */
    void delete(UUID id);
}
