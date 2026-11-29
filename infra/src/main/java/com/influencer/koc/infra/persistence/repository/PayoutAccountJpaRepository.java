package com.influencer.koc.infra.persistence.repository;

import com.influencer.koc.infra.persistence.entity.PayoutAccountEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PayoutAccountJpaRepository extends JpaRepository<PayoutAccountEntity, UUID> {

    /** Mỗi KOC một dòng (service upsert theo kocId; bảng không có unique constraint). */
    Optional<PayoutAccountEntity> findFirstByKocIdOrderByUpdatedAtDesc(UUID kocId);

    /** Xoá dữ liệu KOC (retention). */
    void deleteByKocId(UUID kocId);
}
