package com.influencer.koc.api.security;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Locale;
import java.util.UUID;

/** Đọc nhanh userId/role từ JWT do identity-service cấp. */
public final class TokenRoles {

    private TokenRoles() {
    }

    public static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    /** Claim role ở dạng lowercase ("koc"/"admin"). */
    public static boolean isAdmin(Jwt jwt) {
        String role = jwt.getClaimAsString(TokenClaims.ROLE);
        return role != null && "admin".equals(role.toLowerCase(Locale.ROOT));
    }
}
