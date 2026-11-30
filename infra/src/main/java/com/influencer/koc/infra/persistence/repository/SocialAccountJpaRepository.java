package com.influencer.koc.infra.persistence.repository;

import com.influencer.koc.core.domain.model.SocialAccount;
import com.influencer.koc.infra.persistence.entity.SocialAccountEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface SocialAccountJpaRepository extends JpaRepository<SocialAccountEntity, UUID>,
        JpaSpecificationExecutor<SocialAccountEntity> {

    List<SocialAccountEntity> findByKocId(UUID kocId);

    List<SocialAccountEntity> findByKocIdIn(Collection<UUID> kocIds);

    void deleteByKocId(UUID kocId);

    /** Re-verify (A4): account OAuth đã lưu token mã hóa. */
    List<SocialAccountEntity> findBySourceAndOauthTokenEncryptedNotNull(SocialAccount.Source source);

    List<SocialAccountEntity> findByOauthTokenEncryptedNotNull();

    @Modifying
    @Query("update SocialAccountEntity a set a.needsReauth = true where a.id = :id and "
            + "(a.oauthRefreshEncrypted = :token or (a.oauthRefreshEncrypted is null and :token is null))")
    int markNeedsReauthIfRefreshMatches(@Param("id") UUID id, @Param("token") String token);
}
