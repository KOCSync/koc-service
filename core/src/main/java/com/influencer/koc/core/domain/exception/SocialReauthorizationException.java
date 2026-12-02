package com.influencer.koc.core.domain.exception;

public class SocialReauthorizationException extends BadRequestException {
    public SocialReauthorizationException() {
        this("TikTok");
    }

    public SocialReauthorizationException(String platform) {
        super("Phiên " + platform + " đã hết hạn. Vui lòng xác thực lại tài khoản.");
    }
}
