package com.influencer.koc.api.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** JWT thiếu sub / sub không phải UUID → validator fail → resource server trả 401 thay vì controller nổ 500. */
class SecurityConfigSubjectValidatorTest {

    private static Jwt jwt(String sub) {
        Jwt.Builder b = Jwt.withTokenValue("t").header("alg", "RS256").claim("role", "koc")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60));
        if (sub != null) {
            b.subject(sub);
        }
        return b.build();
    }

    @Test
    void subLaUuidThiHopLe() {
        assertThat(SecurityConfig.requireUuidSubject(jwt(UUID.randomUUID().toString())).hasErrors()).isFalse();
    }

    @Test
    void thieuSubThiKhongHopLe() {
        assertThat(SecurityConfig.requireUuidSubject(jwt(null)).hasErrors()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "abc", "1-1-1-1-1", "123", "00000000-0000-0000-0000-00000000000g"})
    void subKhongPhaiUuidThiKhongHopLe(String sub) {
        assertThat(SecurityConfig.requireUuidSubject(jwt(sub)).hasErrors()).isTrue();
    }
}
