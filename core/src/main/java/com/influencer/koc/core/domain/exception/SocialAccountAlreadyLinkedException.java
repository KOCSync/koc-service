package com.influencer.koc.core.domain.exception;

/** 1 tài khoản MXH chỉ được liên kết vào 1 hồ sơ KOC (KOC_003, HTTP 409) — unique ở DB. */
public class SocialAccountAlreadyLinkedException extends DomainException {

    public SocialAccountAlreadyLinkedException() {
        super("Tài khoản mạng xã hội này đã được liên kết với một hồ sơ KOC khác");
    }
}
