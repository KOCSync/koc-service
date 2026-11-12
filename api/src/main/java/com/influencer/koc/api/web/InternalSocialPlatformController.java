package com.influencer.koc.api.web;
import com.influencer.koc.api.web.dto.SocialPlatformResponse;
import com.influencer.koc.core.application.port.in.ManageSocialPlatformUseCase;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
@RestController @RequestMapping("/api/v1/internal/social-platforms")
public class InternalSocialPlatformController {
    private final ManageSocialPlatformUseCase useCase; private final byte[] expected;
    public InternalSocialPlatformController(ManageSocialPlatformUseCase useCase,
            @Value("${app.internal.secret}") String secret){
        if(secret==null||secret.isEmpty()) throw new IllegalStateException("app.internal.secret is required");
        this.useCase=useCase; this.expected=secret.getBytes(StandardCharsets.UTF_8);
    }
    @GetMapping public List<SocialPlatformResponse> list(@RequestHeader(name="X-Internal-Secret",required=false) String secret){
        byte[] actual=secret==null?new byte[0]:secret.getBytes(StandardCharsets.UTF_8);
        if(!MessageDigest.isEqual(expected,actual)) throw new OperationNotPermittedException("Internal secret không hợp lệ");
        return useCase.list().stream().map(SocialPlatformResponse::from).toList();
    }
}
