package com.influencer.koc.core.domain.util;

import com.influencer.koc.core.domain.exception.BadRequestException;

import java.util.regex.Pattern;

/**
 * Định dạng MST cá nhân và số CCCD của hồ sơ thuế.
 * <ul>
 *   <li>MST: 10 chữ số, 10 chữ số + "-" + 3 chữ số (đơn vị phụ thuộc), hoặc 12 chữ số
 *       (MST cá nhân mới = số định danh cá nhân/CCCD).</li>
 *   <li>CCCD: đúng 12 chữ số.</li>
 * </ul>
 * Chỉ trim hai đầu trước khi kiểm; khoảng trắng/dấu ở giữa là sai định dạng.
 * {@code \d} của java.util.regex chỉ khớp 0-9 ASCII (không nhận chữ số full-width).
 * Message lỗi KHÔNG chứa giá trị khai báo (PII).
 */
public final class TaxIdentifiers {

    public static final String TAX_CODE_REGEX = "^(\\d{10}(-\\d{3})?|\\d{12})$";
    public static final String ID_NUMBER_REGEX = "^\\d{12}$";

    public static final String TAX_CODE_MESSAGE =
            "Mã số thuế phải gồm 10 chữ số, 10 chữ số kèm '-' và 3 chữ số (vd 0312345678-001), hoặc 12 chữ số (số CCCD)";
    public static final String ID_NUMBER_MESSAGE = "Số CCCD phải gồm đúng 12 chữ số";

    private static final Pattern TAX_CODE = Pattern.compile(TAX_CODE_REGEX);
    private static final Pattern ID_NUMBER = Pattern.compile(ID_NUMBER_REGEX);

    private TaxIdentifiers() {
    }

    /** Trim hai đầu; rỗng/toàn khoảng trắng → null (patch: giữ nguyên). */
    public static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** null = không khai (hợp lệ); còn lại phải khớp định dạng, sai → {@link BadRequestException}. */
    public static void requireValidTaxCode(String normalized) {
        if (normalized != null && !TAX_CODE.matcher(normalized).matches()) {
            throw new BadRequestException(TAX_CODE_MESSAGE);
        }
    }

    public static void requireValidIdNumber(String normalized) {
        if (normalized != null && !ID_NUMBER.matcher(normalized).matches()) {
            throw new BadRequestException(ID_NUMBER_MESSAGE);
        }
    }
}
