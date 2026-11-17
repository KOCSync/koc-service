package com.influencer.koc.infra.persistence.adapter;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class UniqueViolationTest {

    private static DataIntegrityViolationException wrap(String sqlState) {
        return new DataIntegrityViolationException("x",
                new RuntimeException("hibernate", new SQLException("pg", sqlState)));
    }

    @Test
    void uniqueViolation_laTrung() {
        assertThat(UniqueViolation.is(wrap("23505"))).isTrue();
    }

    @Test
    void loiDuLieuKhac_khongPhaiTrung() {
        assertThat(UniqueViolation.is(wrap("22001"))).isFalse(); // value too long
        assertThat(UniqueViolation.is(wrap("23502"))).isFalse(); // not null
        assertThat(UniqueViolation.is(new DataIntegrityViolationException("no cause"))).isFalse();
    }
}
