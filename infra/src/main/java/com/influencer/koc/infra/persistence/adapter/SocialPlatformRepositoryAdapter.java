package com.influencer.koc.infra.persistence.adapter;
import com.influencer.koc.core.application.port.out.SocialPlatformRepositoryPort;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialPlatform;
import com.influencer.koc.infra.persistence.entity.SocialPlatformEntity;
import com.influencer.koc.infra.persistence.repository.SocialPlatformJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;
@Component @Transactional(readOnly = true)
public class SocialPlatformRepositoryAdapter implements SocialPlatformRepositoryPort {
    private final SocialPlatformJpaRepository repository;
    public SocialPlatformRepositoryAdapter(SocialPlatformJpaRepository repository) { this.repository=repository; }
    public List<SocialPlatform> findAll(){return repository.findAll().stream().map(SocialPlatformEntity::toDomain).toList();}
    public Optional<SocialPlatform> findByCode(PlatformType code){return repository.findById(code).map(SocialPlatformEntity::toDomain);}
    @Transactional public SocialPlatform save(SocialPlatform platform){
        SocialPlatformEntity entity=repository.findById(platform.getCode())
                .orElseGet(() -> SocialPlatformEntity.from(platform));
        entity.apply(platform); return repository.save(entity).toDomain();
    }
}
