package com.influencer.koc.api.web;

import com.fasterxml.jackson.databind.DeserializationFeature;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Request JSON chặt hơn mặc định của Jackson:
 * <ul>
 *   <li>số thập phân (1.5) cho field int/long → 400 thay vì bị cắt thành 1;</li>
 *   <li>enum gửi dạng số thứ tự (0, 1) → 400 thay vì map ngầm theo ordinal.</li>
 * </ul>
 * Chặn số/boolean → String nằm ở {@link StrictJsonMvcConfig} (chỉ converter MVC).
 */
@Configuration
public class JacksonRequestConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer strictRequestJson() {
        return builder -> builder
                .featuresToDisable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .featuresToEnable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS);
    }
}
