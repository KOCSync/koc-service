package com.influencer.koc.infra.persistence.entity;

import com.influencer.koc.core.domain.model.PayoutAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;
import java.util.UUID;

/** Bảng {@code koc_payout_accounts} — số tài khoản chỉ lưu dạng mã hoá (AES-256-GCM, PII key). */
@Entity
@Table(name = "koc_payout_accounts")
@EntityListeners(AuditingEntityListener.class)
public class PayoutAccountEntity {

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
    @Column(name = "id")
    private UUID id;

    @Column(name = "koc_id")
    private UUID kocId;

    @Column(name = "bank_bin", length = 6)
    private String bankBin;

    @Column(name = "account_number_encrypted", length = 512)
    private String accountNumberEncrypted;

    @Column(name = "account_holder_name", length = 100)
    private String accountHolderName;

    protected PayoutAccountEntity() {
    }

    public static PayoutAccountEntity from(PayoutAccount account, String accountNumberEncrypted) {
        PayoutAccountEntity e = new PayoutAccountEntity();
        e.id = account.getId();
        e.kocId = account.getKocId();
        e.apply(account, accountNumberEncrypted);
        return e;
    }

    public void apply(PayoutAccount account, String accountNumberEncrypted) {
        this.bankBin = account.getBankBin();
        this.accountNumberEncrypted = accountNumberEncrypted;
        this.accountHolderName = account.getAccountHolderName();
    }

    public PayoutAccount toDomain(String accountNumber) {
        return PayoutAccount.restore(id, kocId, bankBin, accountNumber, accountHolderName);
    }

    public String getAccountNumberEncrypted() {
        return accountNumberEncrypted;
    }

    public UUID getId() {
        return id;
    }
}
