package com.influencer.koc.core.domain.model;

import java.security.SecureRandom;
import java.util.function.Predicate;

public final class KocCodeGenerator {

    private static final String PREFIX = "KOC";
    private static final int CODE_LENGTH = 9;
    private static final SecureRandom RANDOM = new SecureRandom();

    private KocCodeGenerator() {}

    public static String generate(Predicate<String> isDuplicate) {
        for (int attempt = 0; attempt < 100; attempt++) {
            String code = PREFIX + String.format("%06d", RANDOM.nextInt(1_000_000));
            if (!isDuplicate.test(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Không thể sinh mã KOC duy nhất sau 100 lần thử");
    }
}