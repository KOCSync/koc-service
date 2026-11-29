package com.influencer.koc.core.domain.model;

import com.influencer.koc.core.domain.exception.BadRequestException;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Tài khoản ngân hàng nhận thù lao của KOC (payment-service chi qua PayOS) — mỗi KOC một tài khoản, upsert theo kocId.
 * Số tài khoản là PII: adapter mã hoá trước khi lưu, không log.
 */
public class PayoutAccount {

    /** Mã BIN ngân hàng (NAPAS / VietQR) 6 số, vd 970415. */
    private static final Pattern BIN = Pattern.compile("^\\d{6}$");
    /** Khớp kiểm tra của payment-service (PayOS). */
    private static final Pattern ACCOUNT = Pattern.compile("^[0-9A-Za-z]{4,30}$");
    private static final Pattern HOLDER = Pattern.compile("^[A-Z ]{2,100}$");

    private final UUID id;
    private final UUID kocId;
    private String bankBin;
    private String accountNumber;
    private String accountHolderName;

    private PayoutAccount(UUID id, UUID kocId, String bankBin, String accountNumber, String accountHolderName) {
        this.id = Objects.requireNonNull(id, "id");
        this.kocId = Objects.requireNonNull(kocId, "kocId");
        this.bankBin = bankBin;
        this.accountNumber = accountNumber;
        this.accountHolderName = accountHolderName;
    }

    public static PayoutAccount create(UUID kocId, String bankBin, String accountNumber, String accountHolderName) {
        PayoutAccount account = new PayoutAccount(UUID.randomUUID(), kocId, null, null, null);
        account.change(bankBin, accountNumber, accountHolderName);
        return account;
    }

    public static PayoutAccount restore(UUID id, UUID kocId, String bankBin, String accountNumber,
                                        String accountHolderName) {
        return new PayoutAccount(id, kocId, bankBin, accountNumber, accountHolderName);
    }

    /** Thay toàn bộ (cả 3 trường bắt buộc). Tên chủ tài khoản chuẩn hoá: in hoa, bỏ dấu (như ngân hàng in). */
    public void change(String bankBin, String accountNumber, String accountHolderName) {
        String bin = bankBin == null ? "" : bankBin.strip();
        String number = accountNumber == null ? "" : accountNumber.replace(" ", "").strip();
        String holder = normalizeHolder(accountHolderName);
        if (!BIN.matcher(bin).matches()) {
            throw new BadRequestException("Mã ngân hàng (BIN) phải gồm 6 chữ số");
        }
        if (!ACCOUNT.matcher(number).matches()) {
            throw new BadRequestException("Số tài khoản 4-30 ký tự, chỉ gồm chữ và số");
        }
        if (!HOLDER.matcher(holder).matches()) {
            throw new BadRequestException("Tên chủ tài khoản 2-100 ký tự, chỉ gồm chữ cái");
        }
        this.bankBin = bin;
        this.accountNumber = number;
        this.accountHolderName = holder;
    }

    static String normalizeHolder(String name) {
        if (name == null) {
            return "";
        }
        String noMarks = Normalizer.normalize(name.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return noMarks.toUpperCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
    }

    /** 4 số cuối — hiển thị cho người khác ngoài chính KOC. */
    public String maskedAccountNumber() {
        if (accountNumber == null) {
            return null;
        }
        int n = accountNumber.length();
        return "•".repeat(Math.max(0, n - 4)) + accountNumber.substring(Math.max(0, n - 4));
    }

    public UUID getId() {
        return id;
    }

    public UUID getKocId() {
        return kocId;
    }

    public String getBankBin() {
        return bankBin;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public String getAccountHolderName() {
        return accountHolderName;
    }
}
