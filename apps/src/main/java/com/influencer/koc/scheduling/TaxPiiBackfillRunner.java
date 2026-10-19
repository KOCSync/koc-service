package com.influencer.koc.scheduling;

import com.influencer.koc.core.application.port.out.PiiCipherPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A7 — backfill CCCD: đọc dữ liệu plaintext cũ ở cột {@code id_number},
 * mã hóa AES vào {@code id_number_encrypted}. Idempotent — chỉ xử lý hàng
 * chưa có ciphertext; cột plaintext cũ được xóa sau khi migrate (psql/Liquibase).
 */
@Component
public class TaxPiiBackfillRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TaxPiiBackfillRunner.class);

    private final JdbcTemplate jdbc;
    private final PiiCipherPort piiCipher;

    public TaxPiiBackfillRunner(JdbcTemplate jdbc, PiiCipherPort piiCipher) {
        this.jdbc = jdbc;
        this.piiCipher = piiCipher;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<Map<String, Object>> rows;
        try {
            rows = jdbc.queryForList(
                    "SELECT id, id_number FROM tax_profiles "
                            + "WHERE id_number IS NOT NULL AND id_number_encrypted IS NULL");
        } catch (Exception e) {
            // Cột plaintext cũ đã drop sau khi migrate — coi như backfill xong.
            log.debug("A7 backfill bỏ qua (cột id_number cũ không còn): {}", e.getMessage());
            return;
        }
        int migrated = 0;
        for (Map<String, Object> row : rows) {
            UUID id = (UUID) row.get("id");
            String plain = (String) row.get("id_number");
            jdbc.update("UPDATE tax_profiles SET id_number_encrypted = ? WHERE id = ?",
                    piiCipher.encrypt(plain), id);
            migrated++;
        }
        if (migrated > 0) {
            log.info("A7 backfill: đã mã hóa {} số CCCD plaintext -> id_number_encrypted", migrated);
        }
    }
}
