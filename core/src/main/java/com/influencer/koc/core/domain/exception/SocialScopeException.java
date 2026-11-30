package com.influencer.koc.core.domain.exception;

/** The user must grant the permissions needed to read platform statistics. */
public class SocialScopeException extends BadRequestException {
    public SocialScopeException() {
        super("Vui lòng xác thực lại và cấp quyền truy cập TikTok cần thiết.");
    }
}
