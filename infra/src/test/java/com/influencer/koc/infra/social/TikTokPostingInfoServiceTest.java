package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.*;
import com.influencer.koc.core.application.service.TikTokPostingInfoService;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.exception.SocialReauthorizationException;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;
import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TikTokPostingInfoServiceTest {
    @Test
    void refusesAnotherKocsAccountBeforeDecrypting() {
        var accounts = mock(SocialAccountRepositoryPort.class);
        var api = mock(PlatformApiPort.class);
        var posting = mock(TikTokPostingPort.class);
        var cipher = mock(TokenCipherPort.class);
        var account = SocialAccount.create(UUID.randomUUID(), PlatformType.TIKTOK, "test", Instant.now());
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        var service = new TikTokPostingInfoService(accounts, api, posting, cipher, Clock.systemUTC());
        assertThatThrownBy(() -> service.getCreatorInfo(UUID.randomUUID(), account.getId()))
                .isInstanceOf(OperationNotPermittedException.class);
        verifyNoInteractions(api, posting, cipher);
    }

    @Test
    void marksExpiredRefreshAndDoesNotCallPostingApi() {
        var accounts = mock(SocialAccountRepositoryPort.class);
        var api = mock(PlatformApiPort.class);
        var posting = mock(TikTokPostingPort.class);
        var cipher = mock(TokenCipherPort.class);
        UUID kocId = UUID.randomUUID();
        var account = SocialAccount.create(kocId, PlatformType.TIKTOK, "test", Instant.now());
        account.storeOAuthTokens("access-encrypted", "refresh-encrypted", Instant.EPOCH, Instant.now());
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        when(cipher.decrypt("refresh-encrypted")).thenReturn("refresh");
        when(api.refreshAccessToken("refresh")).thenThrow(new SocialReauthorizationException());
        var service = new TikTokPostingInfoService(accounts, api, posting, cipher, Clock.systemUTC());
        assertThatThrownBy(() -> service.getCreatorInfo(kocId, account.getId())).isInstanceOf(SocialReauthorizationException.class);
        verify(accounts).markNeedsReauthIfRefreshMatches(account.getId(), "refresh-encrypted");
        verifyNoInteractions(posting);
    }
}
