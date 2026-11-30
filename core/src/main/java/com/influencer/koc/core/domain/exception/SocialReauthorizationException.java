package com.influencer.koc.core.domain.exception;

public class SocialReauthorizationException extends BadRequestException {
    public SocialReauthorizationException() {
        super("Phiên TikTok đã hết hạn. Vui lòng xác thực lại tài khoản.");
    }
}
