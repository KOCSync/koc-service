package com.influencer.koc.core.application.port.out;

/**
 * Mã hóa/giải mã token OAuth trước khi lưu DB (fix A4) — token KHÔNG bao giờ
 * để plaintext. Adapter AES-256-GCM ở infra; core chỉ khai báo port.
 */
public interface TokenCipherPort {

    /** Mã hóa plaintext → chuỗi an toàn lưu DB. */
    String encrypt(String plain);

    /** Giải mã chuỗi từ DB → plaintext (chỉ trong bộ nhớ, không log). */
    String decrypt(String encrypted);
}
