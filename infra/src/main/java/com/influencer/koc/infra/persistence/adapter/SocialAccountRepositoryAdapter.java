package com.influencer.koc.infra.persistence.adapter;

import com.influencer.koc.core.application.port.in.KocSearchCriteria;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.domain.exception.SocialAccountAlreadyLinkedException;
import com.influencer.koc.core.domain.model.SocialAccount;
import com.influencer.koc.infra.persistence.entity.SocialAccountEntity;
import com.influencer.koc.infra.persistence.repository.SocialAccountJpaRepository;
import com.influencer.koc.infra.persistence.spec.SocialAccountSpec;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Adapter JPA cho tài khoản MXH. */
@Component
@Transactional(readOnly = true)
public class SocialAccountRepositoryAdapter implements SocialAccountRepositoryPort {

    private final SocialAccountJpaRepository jpaRepository;

    public SocialAccountRepositoryAdapter(SocialAccountJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    @Transactional
    public SocialAccount save(SocialAccount account) {
        SocialAccountEntity entity = jpaRepository.findById(account.getId())
                .map(existing -> {
                    existing.apply(account);
                    return existing;
                })
                .orElseGet(() -> SocialAccountEntity.from(account));
        try {
            // saveAndFlush để unique violation (platform, handle) nảy ngay trong try-catch.
            return jpaRepository.saveAndFlush(entity).toDomain();
        } catch (DataIntegrityViolationException ex) {
            if (UniqueViolation.is(ex)) {
                throw new SocialAccountAlreadyLinkedException();
            }
            throw ex;
        }
    }

    @Override
    public Optional<SocialAccount> findById(UUID id) {
        return jpaRepository.findById(id).map(SocialAccountEntity::toDomain);
    }

    @Override
    @Transactional
    public boolean markNeedsReauthIfRefreshMatches(UUID id, String refreshEncrypted) {
        return jpaRepository.markNeedsReauthIfRefreshMatches(id, refreshEncrypted) > 0;
    }

    @Override
    public List<SocialAccount> findByKocId(UUID kocId) {
        return jpaRepository.findByKocId(kocId).stream().map(SocialAccountEntity::toDomain).toList();
    }

    @Override
    public List<SocialAccount> findByKocIdIn(Collection<UUID> kocIds) {
        return jpaRepository.findByKocIdIn(kocIds).stream().map(SocialAccountEntity::toDomain).toList();
    }

    @Override
    @Transactional
    public void deleteById(UUID id) {
        jpaRepository.deleteById(id);
    }

    @Override
    public Set<UUID> findKocIdsMatching(KocSearchCriteria criteria) {
        return jpaRepository.findAll(SocialAccountSpec.from(criteria)).stream()
                .map(SocialAccountEntity::getKocId)
                .collect(Collectors.toSet());
    }

    @Override
    public List<SocialAccount> findReverifyTargets() {
        return jpaRepository
                .findByOauthTokenEncryptedNotNull()
                .stream()
                .map(SocialAccountEntity::toDomain)
                .toList();
    }
}
