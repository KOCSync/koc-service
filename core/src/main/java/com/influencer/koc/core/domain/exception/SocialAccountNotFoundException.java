package com.influencer.koc.core.domain.exception;

import java.util.UUID;

/** Không tìm thấy tài khoản MXH (KOC_004, HTTP 404). */
public class SocialAccountNotFoundException extends DomainException {

    public SocialAccountNotFoundException(UUID id) {
        super("SocialAccount not found with id: '" + id + "'");
    }
}
