package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.application.port.in.GetInvitationQuery.InvitationView;

import java.util.UUID;

/**
 * KOC phản hồi lời mời — dòng chảy đúng theo yêu cầu "KOC cần có kiến
 * thức về sản phẩm": phải confirm-knowledge TRƯỚC khi accept.
 */
public interface RespondInvitationUseCase {

    /** Xác nhận đã đọc/hiểu kiến thức sản phẩm (chỉ khi status = PENDING). */
    InvitationView confirmKnowledge(UUID kocId, UUID invitationId);

    /** Accept — bắt buộc knowledgeConfirmed = true (403 nếu chưa). */
    InvitationView accept(UUID kocId, UUID invitationId);

    /** Reject — không cần xác nhận kiến thức. */
    InvitationView reject(UUID kocId, UUID invitationId);
}
