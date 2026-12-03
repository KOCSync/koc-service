package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.*;
import com.influencer.koc.core.application.service.*;
import com.influencer.koc.core.domain.model.*;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import org.junit.jupiter.api.*;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class YouTubePublishingPermissionsTest {
    private final SocialAccountRepositoryPort accounts=mock(SocialAccountRepositoryPort.class);
    private final KycGatewayPort kyc=mock(KycGatewayPort.class);
    private final TokenCipherPort cipher=mock(TokenCipherPort.class);
    private final ReverifyService refresh=mock(ReverifyService.class);
    private final YouTubePublishingPort provider=mock(YouTubePublishingPort.class);
    private final Instant now=Instant.parse("2026-12-03T05:00:00Z");
    private final UUID koc=UUID.randomUUID();
    private final SocialAccount account=SocialAccount.create(koc,PlatformType.YOUTUBE,"UCfixture",now);
    private final YouTubePublishingService service=new YouTubePublishingService(accounts,kyc,cipher,refresh,provider,Clock.fixed(now,ZoneOffset.UTC));
    @BeforeEach void fixture(){
        account.applyOAuthData(SocialAccount.Source.OAUTH_YOUTUBE,"UCfixture",1,null,now);
        account.setPlatformIdentity("UCfixture",null,null,"Fixture");
        account.storeOAuthTokens("cipher-access","cipher-refresh",now.plusSeconds(3600),now);
        account.storeGrantedScopes(YouTubePublishingService.UPLOAD+" "+YouTubePublishingService.ANALYTICS);
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        when(kyc.getRecord(koc)).thenReturn(Optional.of(new KycGatewayPort.KycRecord("APPROVED",null,null)));
        when(cipher.decrypt("cipher-access")).thenReturn("synthetic-access");
    }
    @Test void declinedCannotStartResumeUploadOrReadAnalytics(){
        for(String status:List.of("DECLINED","SANDBOX_DECLINED","IN_REVIEW","NOT_STARTED")){
            when(kyc.getRecord(koc)).thenReturn(Optional.of(new KycGatewayPort.KycRecord(status,null,null)));
            assertThatThrownBy(()->service.check(koc,account.getId())).isInstanceOf(OperationNotPermittedException.class);
            assertThatThrownBy(()->service.probe(koc,account.getId(),"session",100)).isInstanceOf(OperationNotPermittedException.class);
            assertThatThrownBy(()->service.upload(koc,account.getId(),"session",100,0,new byte[100])).isInstanceOf(OperationNotPermittedException.class);
            assertThatThrownBy(()->service.analytics(koc,account.getId(),"abcdefghijk","2026-11-01","2026-11-30")).isInstanceOf(OperationNotPermittedException.class);
        }
        verifyNoInteractions(provider,cipher);
    }
    @Test void linkedReadonlyChannelDoesNotImplyUploadPermission(){
        account.storeGrantedScopes("https://www.googleapis.com/auth/youtube.readonly");
        assertThatThrownBy(()->service.check(koc,account.getId())).isInstanceOf(YouTubePublishingPort.Failure.class).hasMessage("PERMISSION_REQUIRED");
        verifyNoInteractions(provider,cipher);
    }
    @Test void anotherKocCannotUseTheLinkedChannelsToken(){
        assertThatThrownBy(()->service.check(UUID.randomUUID(),account.getId())).isInstanceOf(OperationNotPermittedException.class);
        verifyNoInteractions(provider,cipher,kyc);
    }
    @Test void aRevokedGrantCannotBeUsedEvenBeforeAccessTokenExpiry(){
        account.setNeedsReauth(true);
        assertThatThrownBy(()->service.check(koc,account.getId())).isInstanceOf(YouTubePublishingPort.Failure.class).hasMessage("REAUTH_REQUIRED");
        verifyNoInteractions(provider,cipher);
    }
    @Test void validGrantCanStartOnlyAfterExplicitConsent(){
        var settings=new YouTubePublishingPort.Settings("Title","Description","public",false,false,true);
        when(provider.initiate(koc,"synthetic-access",settings,100)).thenReturn("opaque-session");
        assertThat(service.initiate(koc,account.getId(),settings,100)).isEqualTo("opaque-session");
        var denied=new YouTubePublishingPort.Settings("Title","Description","public",false,false,false);
        assertThatThrownBy(()->service.initiate(koc,account.getId(),denied,100)).isInstanceOf(com.influencer.koc.core.domain.exception.BadRequestException.class);
        verify(provider,times(1)).initiate(any(),any(),any(),anyLong());
    }
}
