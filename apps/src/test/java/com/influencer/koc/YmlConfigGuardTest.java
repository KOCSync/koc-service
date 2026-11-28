package com.influencer.koc;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

class YmlConfigGuardTest {

    private java.util.Properties loadYml() {
        YamlPropertiesFactoryBean factory = new YamlPropertiesFactoryBean();
        factory.setResources(new ClassPathResource("application.yml"));
        java.util.Properties props = factory.getObject();
        assertThat(props).as("application.yml must be readable from classpath").isNotNull();
        return props;
    }

    @Test
    void app_oauth_frontendUrl_phaiNamDuoiApp() {
        assertThat(loadYml().getProperty("app.oauth.frontend-url"))
                .as("app.oauth.frontend-url phai duoi app: (khong phai root oauth:), "
                        + "SocialOAuthController doc ${app.oauth.frontend-url}, "
                        + "neu sai tang thi popup redirect ve localhost")
                .contains("OAUTH_FRONTEND_URL");
    }

    @Test
    void app_oauth_reverifyCron_phaiNamDuoiApp() {
        assertThat(loadYml().getProperty("app.oauth.reverify-cron"))
                .as("app.oauth.reverify-cron phai duoi app:, "
                        + "ReverifyScheduler doc ${app.oauth.reverify-cron}, "
                        + "neu sai tang thi cron luon dung default (6h)")
                .contains("OAUTH_REVERIFY_CRON");
    }
}