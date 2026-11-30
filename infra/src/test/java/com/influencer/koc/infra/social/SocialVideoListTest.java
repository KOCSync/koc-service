package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.*;
import com.influencer.koc.core.application.service.SocialVideoQueryService;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;
import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SocialVideoListTest {
    @Test
    void rejectsAnotherOwnersAccountBeforeCallingTikTokOrDecrypting() {
        var accounts = mock(SocialAccountRepositoryPort.class);
        var api = mock(PlatformApiPort.class);
        var cipher = mock(TokenCipherPort.class);
        var account = SocialAccount.create(UUID.randomUUID(), PlatformType.TIKTOK, "example", Instant.now());
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        var service = new SocialVideoQueryService(accounts, Map.of(PlatformType.TIKTOK, api), cipher, Clock.systemUTC());
        assertThatThrownBy(() -> service.listTikTokVideos(UUID.randomUUID(), account.getId(), null, 20))
                .isInstanceOf(OperationNotPermittedException.class);
        verifyNoInteractions(api, cipher);
    }
}
