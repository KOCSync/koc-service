package com.influencer.koc.infra.social;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class FacebookGraphApiClientContextTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withPropertyValues(
                    "social.oauth.facebook.client-id=test-id",
                    "social.oauth.facebook.client-secret=test-secret",
                    "social.oauth.facebook.redirect-uri=http://localhost/callback"
            )
            .withUserConfiguration(TestConfig.class, FacebookGraphApiClient.class);

    @EnableConfigurationProperties(FacebookOAuthProperties.class)
    static class TestConfig {
    }

    @Test
    void beanTaoDuoc() {
        runner.run(ctx ->
                assertThat(ctx).hasSingleBean(FacebookGraphApiClient.class)
        );
    }
}