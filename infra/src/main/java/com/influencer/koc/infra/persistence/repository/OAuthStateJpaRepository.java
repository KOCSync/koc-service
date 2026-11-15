package com.influencer.koc.infra.persistence.repository;

import com.influencer.koc.infra.persistence.entity.OAuthStateEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface OAuthStateJpaRepository extends JpaRepository<OAuthStateEntity, String> {

    @Query(value = "SELECT * FROM oauth_states WHERE state = :state FOR UPDATE", nativeQuery = true)
    Optional<OAuthStateEntity> findByStateForUpdate(@Param("state") String state);

    @Modifying(clearAutomatically = true)
    @Query(value = "DELETE FROM oauth_states WHERE state = :state", nativeQuery = true)
    int deleteByState(@Param("state") String state);

    @Modifying(clearAutomatically = true)
    @Query(value = "DELETE FROM oauth_states WHERE expires_at < :now", nativeQuery = true)
    int deleteExpiredBefore(@Param("now") LocalDateTime now);
}