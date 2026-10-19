package com.influencer.koc.core.domain.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentHashTest {

    private static final String KEY = "test-key";

    @Test
    void normalize_boSpaceDash_uppercase() {
        assertThat(DocumentHash.normalize(" 012 345-678 901 ")).isEqualTo("012345678901");
        assertThat(DocumentHash.normalize(null)).isNull();
        assertThat(DocumentHash.normalize("   ")).isEqualTo("");
    }

    @Test
    void hmacSha256_isStandardRfc4231Vector() {
        // Vector chuẩn HMAC-SHA256: key="key", msg="The quick brown fox..."
        String hash = DocumentHash.hmacSha256("The quick brown fox jumps over the lazy dog", "key");
        assertThat(hash).isEqualTo(
                "f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8");
    }

    @Test
    void of_sameInputSameHash_differentInputDifferentHash() {
        String a = DocumentHash.of("012 345-678 901", KEY);
        String b = DocumentHash.of("012345678901", KEY); // normalize khac ky tu goc, hash cung
        String c = DocumentHash.of("012345678902", KEY);

        assertThat(a).isEqualTo(b);
        assertThat(a).isNotEqualTo(c);
        assertThat(a).hasSize(64); // HMAC-SHA256 hex
    }

    @Test
    void blankKey_failFast() {
        assertThatThrownBy(() -> DocumentHash.of("123456789", ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("KYC_DOCUMENT_HMAC_KEY");
        assertThatThrownBy(() -> DocumentHash.hmacSha256("123", null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void blankValue_returnsNull() {
        assertThat(DocumentHash.of("   ", KEY)).isNull();
        assertThat(DocumentHash.hmacSha256(null, KEY)).isNull();
    }
}
