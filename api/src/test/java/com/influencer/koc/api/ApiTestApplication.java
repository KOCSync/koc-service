package com.influencer.koc.api;

import com.influencer.koc.api.security.WebSecurityProperties;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Điểm neo cho @WebMvcTest của module api (module này không có class @SpringBootApplication).
 * Không component-scan: từng test tự @Import controller/handler/security cần dùng.
 */
@SpringBootConfiguration
@EnableConfigurationProperties(WebSecurityProperties.class)
public class ApiTestApplication {
}
