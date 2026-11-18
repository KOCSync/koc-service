package com.influencer.koc.infra.social;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class InstagramGraphApiClientContextTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withPropertyValues(
                    "social.oauth.instagram.client-id=test-id",
                    "social.oauth.instagram.client-secret=test-secret",
                    "social.oauth.instagram.redirect-uri=http://localhost/callback"
            )
            .withUserConfiguration(TestConfig.class, InstagramGraphApiClient.class);

    @EnableConfigurationProperties(InstagramOAuthProperties.class)
    static class TestConfig {
    }

    @Test
    void beanTaoDuoc() {
        runner.run(ctx ->
                assertThat(ctx).hasSingleBean(InstagramGraphApiClient.class)
        );
    }
}