package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.GetSocialAccountQuery;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.domain.model.SocialAccount;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Đọc tài khoản MXH. */
public class SocialAccountQueryService implements GetSocialAccountQuery {

    private final SocialAccountRepositoryPort repository;

    public SocialAccountQueryService(SocialAccountRepositoryPort repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    @Override
    public List<SocialAccount> listByKocId(UUID kocId) {
        return repository.findByKocId(kocId);
    }

    @Override
    public List<SocialAccount> listByKocIds(Collection<UUID> kocIds) {
        if (kocIds == null || kocIds.isEmpty()) {
            return List.of();
        }
        return repository.findByKocIdIn(kocIds);
    }
}
