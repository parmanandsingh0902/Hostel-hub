package com.hostelhub.security;

import com.hostelhub.config.SecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.env.Environment;

import static org.assertj.core.api.Assertions.assertThat;

class CorsConfigurationUnitTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner();

    private Throwable getRootCause(Throwable t) {
        return NestedExceptionUtils.getMostSpecificCause(t);
    }

    @Test
    @DisplayName("Production: Fails startup when CORS_ALLOWED_ORIGINS contains localhost in prod profile")
    void testProductionStartup_FailsWithLocalhostCorsOrigins() {
        contextRunner
                .withUserConfiguration(TestCorsConfig.class)
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "app.cors.allowed-origins=http://localhost:8080,https://hostelhub.vercel.app"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable root = getRootCause(context.getStartupFailure());
                    assertThat(root)
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("cannot use localhost/127.0.0.1 in CORS allowed origins");
                });
    }

    @Test
    @DisplayName("Production: Fails startup when CORS_ALLOWED_ORIGINS contains 127.0.0.1 in prod profile")
    void testProductionStartup_FailsWithLoopbackIpCorsOrigins() {
        contextRunner
                .withUserConfiguration(TestCorsConfig.class)
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "app.cors.allowed-origins=http://127.0.0.1:8080"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable root = getRootCause(context.getStartupFailure());
                    assertThat(root)
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("cannot use localhost/127.0.0.1 in CORS allowed origins");
                });
    }

    @Test
    @DisplayName("Production: Startup succeeds with valid HTTPS domain in prod profile")
    void testProductionStartup_SucceedsWithValidCorsOrigins() {
        contextRunner
                .withUserConfiguration(TestCorsConfig.class)
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "app.cors.allowed-origins=https://hostelhub.vercel.app,https://admin.hostelhub.app"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(SecurityConfig.class);
                });
    }

    @Test
    @DisplayName("Development: Startup succeeds with localhost CORS origins in default profile")
    void testDevelopmentStartup_SucceedsWithLocalhostCorsOrigins() {
        contextRunner
                .withUserConfiguration(TestCorsConfig.class)
                .withPropertyValues(
                        "app.cors.allowed-origins=http://localhost:3000,http://localhost:5173,http://localhost:8080"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(SecurityConfig.class);
                });
    }

    @Configuration
    static class TestCorsConfig {
        @Bean
        public SecurityConfig securityConfig(Environment env) {
            String[] origins = env.getProperty("app.cors.allowed-origins", String[].class, new String[]{"http://localhost:8080"});
            return new SecurityConfig(null, null, null, origins, env);
        }
    }
}
