package com.influencer.koc.infra.persistence.repository;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.infra.persistence.entity.SocialPlatformEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface SocialPlatformJpaRepository extends JpaRepository<SocialPlatformEntity, PlatformType> {}
