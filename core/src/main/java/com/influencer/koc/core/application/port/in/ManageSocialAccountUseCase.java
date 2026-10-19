package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;

import java.util.List;
import java.util.UUID;

/** CRUD tài khoản MXH của KOC — follower/engagement chỉ ghi qua OAuth (fix A1). */
public interface ManageSocialAccountUseCase {

    record CreateCommand(PlatformType platform, String handle) {
    }

    /** Patch semantics: null = giữ nguyên. */
    record UpdateCommand(String handle) {
    }

    SocialAccount create(UUID kocId, CreateCommand command);

    /** isAdmin = true thì bỏ qua kiểm tra chủ sở hữu (ADMIN sửa hộ). */
    SocialAccount update(UUID id, UUID kocId, UpdateCommand command, boolean isAdmin);

    void delete(UUID id, UUID kocId, boolean isAdmin);

    List<SocialAccount> getMine(UUID kocId);

    /** ADMIN verify thủ công — set verifiedAt = now (không thay số liệu). */
    SocialAccount verify(UUID id);
}
