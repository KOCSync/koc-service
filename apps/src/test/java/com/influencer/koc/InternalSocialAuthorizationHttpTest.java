package com.influencer.koc;

import com.influencer.koc.api.web.InternalSocialController;
import com.influencer.koc.core.application.port.in.GetSocialVideoQuery;
import com.influencer.koc.core.domain.exception.*;
import com.influencer.koc.core.domain.model.PlatformType;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.UUID;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class InternalSocialAuthorizationHttpTest {
    @Test void tokenAndScopeFailuresKeepAnActionableInternalContract() throws Exception {
        var query = mock(GetSocialVideoQuery.class);
        var mvc = MockMvcBuilders.standaloneSetup(new InternalSocialController(query, "fixture-secret")).build();
        UUID koc = UUID.randomUUID();
        RuntimeException[] failures = {new SocialReauthorizationException("YouTube"), new SocialScopeException("YouTube")};
        String[] codes = {"REAUTH_REQUIRED", "PERMISSION_REQUIRED"};
        for (int i = 0; i < failures.length; i++) {
            doThrow(failures[i]).when(query).getVideo(koc, PlatformType.YOUTUBE, "abcdefghijk");
            mvc.perform(get("/api/v1/internal/social/youtube/videos/{koc}/{video}", koc, "abcdefghijk")
                    .header("X-Internal-Secret", "fixture-secret"))
                    .andExpect(status().isUnprocessableEntity()).andExpect(header().string("X-Social-Error", codes[i]))
                    .andExpect(jsonPath("$.code").value(codes[i]));
        }
    }
}
