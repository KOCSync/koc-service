package com.influencer.koc.core.application.port.out;

/**
 * Mã hóa/giải mã PII (số CCCD — tax_profiles.id_number) trước khi lưu DB (fix A7).
 * Key riêng với OAuth token (A4) — 1 key 1 mục đích. Adapter AES-256-GCM ở infra.
 */
public interface PiiCipherPort {

    /** Mã hóa plaintext (null-safe) → chuỗi an toàn lưu DB. */
    String encrypt(String plain);

    /** Giải mã chuỗi từ DB → plaintext (chỉ trong bộ nhớ, không log). */
    String decrypt(String encrypted);
}
