package com.influencer.koc.core.domain.model;

import java.util.Objects;
import java.util.UUID;

/**
 * Hồ sơ thuế của KOC (mã số thuế, CCCD, cư trú thuế) — upsert theo kocId.
 * Bảng cũ không có timestamp — giữ nguyên.
 */
public class TaxProfile {

    private final UUID id;
    private final UUID kocId;
    private String taxCode;
    private String idNumber;
    private Boolean taxResident;

    private TaxProfile(UUID id, UUID kocId, String taxCode, String idNumber, Boolean taxResident) {
        this.id = Objects.requireNonNull(id, "id");
        this.kocId = Objects.requireNonNull(kocId, "kocId");
        this.taxCode = taxCode;
        this.idNumber = idNumber;
        this.taxResident = Objects.requireNonNull(taxResident, "taxResident");
    }

    /** Bản ghi mới khi upsert chưa có — taxResident mặc định true (khớp @Builder.Default cũ). */
    public static TaxProfile createEmpty(UUID kocId) {
        return new TaxProfile(UUID.randomUUID(), kocId, null, null, Boolean.TRUE);
    }

    /** Dựng lại từ persistence. */
    public static TaxProfile restore(UUID id, UUID kocId, String taxCode, String idNumber, Boolean taxResident) {
        return new TaxProfile(id, kocId, taxCode, idNumber,
                taxResident != null ? taxResident : Boolean.TRUE);
    }

    /** Patch upsert: field null/blank = giữ nguyên (khớp service cũ). */
    public void applyPatch(String taxCode, String idNumber, Boolean taxResident) {
        if (taxCode != null && !taxCode.isBlank()) {
            this.taxCode = taxCode;
        }
        if (idNumber != null && !idNumber.isBlank()) {
            this.idNumber = idNumber;
        }
        if (taxResident != null) {
            this.taxResident = taxResident;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getKocId() {
        return kocId;
    }

    public String getTaxCode() {
        return taxCode;
    }

    public String getIdNumber() {
        return idNumber;
    }

    public Boolean getTaxResident() {
        return taxResident;
    }
}
