package com.influencer.koc.infra.persistence.entity;

import java.time.LocalDateTime;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import jakarta.persistence.EntityListeners;
import com.influencer.koc.core.domain.model.TaxProfile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.UUID;

/**
 * JPA entity khớp bảng có sẵn {@code tax_profiles} — bảng không có timestamp.
 */
@Entity
@Table(name = "tax_profiles",
        uniqueConstraints = @UniqueConstraint(name = "uk_tax_profiles_koc_id", columnNames = "koc_id"))
@EntityListeners(AuditingEntityListener.class)
public class TaxProfileEntity {

    // ----- 4 cột audit (Spring Data JPA auditing, JpaAuditingConfig) -----
    @CreatedDate
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;
    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    @LastModifiedBy
    @Column(name = "updated_by")
    private UUID updatedBy;


    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "koc_id", nullable = false)
    private UUID kocId;

    @Column(name = "tax_code")
    private String taxCode;

    /**
     * A7 — số CCCD LUÔN mã hóa (AES-256-GCM) trước khi lưu, không bao giờ plaintext.
     * Cột cũ {@code id_number} (plaintext) chỉ dùng để backfill lúc migrate — không map.
     */
    @Column(name = "id_number_encrypted")
    private String idNumberEncrypted;

    @Column(name = "tax_resident", nullable = false)
    private Boolean taxResident;

    protected TaxProfileEntity() {
    }

    public static TaxProfileEntity from(TaxProfile taxProfile, String idNumberEncrypted) {
        TaxProfileEntity entity = new TaxProfileEntity();
        entity.id = taxProfile.getId();
        entity.kocId = taxProfile.getKocId();
        entity.taxCode = taxProfile.getTaxCode();
        entity.idNumberEncrypted = idNumberEncrypted;
        entity.taxResident = taxProfile.getTaxResident();
        return entity;
    }

    /** Cập nhật entity đã nạp từ DB (giữ nguyên id). */
    public void apply(TaxProfile taxProfile, String idNumberEncrypted) {
        this.taxCode = taxProfile.getTaxCode();
        this.idNumberEncrypted = idNumberEncrypted;
        this.taxResident = taxProfile.getTaxResident();
    }

    public TaxProfile toDomain(String idNumber) {
        return TaxProfile.restore(id, kocId, taxCode, idNumber, taxResident);
    }

    public String getIdNumberEncrypted() {
        return idNumberEncrypted;
    }

    public UUID getId() {
        return id;
    }

    public UUID getKocId() {
        return kocId;
    }
}
