package com.influencer.koc.infra.social;

import org.springframework.util.LinkedMultiValueMap;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Helper dùng chung cho Meta Graph clients — bóc hashtag + đổi số. */
final class MetaGraphSupport {

    private MetaGraphSupport() {
    }

    /** Bóc #hashtag từ caption/message — trả lowercase, bỏ ký tự đặc biệt. */
    static List<String> extractHashtags(String text) {
        List<String> tags = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return tags;
        }
        for (String token : text.split("\\s+")) {
            if (token.length() > 1 && token.startsWith("#")) {
                String tag = token.substring(1).replaceAll("[^\\p{L}\\p{Nd}_]", "");
                if (!tag.isEmpty()) {
                    tags.add(tag);
                }
            }
        }
        return tags;
    }

    /** MultiValueMap tiện cho form body (TikTok/token endpoint). */
    static LinkedMultiValueMap<String, String> form(Map<String, String> values) {
        LinkedMultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        values.forEach(body::add);
        return body;
    }

    static String encode(String value) {
        try {
            return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            return value;
        }
    }

    static Long toLong(Object value) {
        if (value == null) return null;
        if (value instanceof Long l) return l;
        if (value instanceof Number n) return n.longValue();
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static Integer toInt(Object value) {
        if (value == null) return null;
        if (value instanceof Integer i) return i;
        if (value instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> mapOf(Object value) {
        return value instanceof Map<?, ?> m ? (Map<String, Object>) m : null;
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> listOf(Object value) {
        return value instanceof List<?> l ? (List<Map<String, Object>>) l : List.of();
    }
}
