package com.influencer.koc.infra.persistence.entity;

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
public class TaxProfileEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "koc_id", nullable = false)
    private UUID kocId;

    @Column(name = "tax_code")
    private String taxCode;

    @Column(name = "id_number")
    private String idNumber;

    @Column(name = "tax_resident", nullable = false)
    private Boolean taxResident;

    protected TaxProfileEntity() {
    }

    public static TaxProfileEntity from(TaxProfile taxProfile) {
        TaxProfileEntity entity = new TaxProfileEntity();
        entity.id = taxProfile.getId();
        entity.kocId = taxProfile.getKocId();
        entity.taxCode = taxProfile.getTaxCode();
        entity.idNumber = taxProfile.getIdNumber();
        entity.taxResident = taxProfile.getTaxResident();
        return entity;
    }

    /** Cập nhật entity đã nạp từ DB (giữ nguyên id). */
    public void apply(TaxProfile taxProfile) {
        this.taxCode = taxProfile.getTaxCode();
        this.idNumber = taxProfile.getIdNumber();
        this.taxResident = taxProfile.getTaxResident();
    }

    public TaxProfile toDomain() {
        return TaxProfile.restore(id, kocId, taxCode, idNumber, taxResident);
    }

    public UUID getId() {
        return id;
    }

    public UUID getKocId() {
        return kocId;
    }
}
