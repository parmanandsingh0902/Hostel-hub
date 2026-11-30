package com.hostelhub.config;

import com.hostelhub.security.JwtUtils;
import com.hostelhub.security.WebSocketAuthChannelInterceptor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.env.Environment;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.mock.env.MockPropertySource;

import java.io.IOException;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductionConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner();

    private Throwable getRootCause(Throwable t) {
        return NestedExceptionUtils.getMostSpecificCause(t);
    }

    // ==========================================
    // 1. JWT SECRET SECURITY TESTS
    // ==========================================

    @Test
    @DisplayName("Production: Fails startup when JWT_SECRET is empty in prod profile")
    void testProductionStartup_FailsWithoutJwtSecret() {
        contextRunner
                .withUserConfiguration(JwtUtils.class)
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "app.jwt.secret="
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable root = getRootCause(context.getStartupFailure());
                    assertThat(root)
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("JWT secret must be configured");
                });
    }

    @Test
    @DisplayName("Production: Fails startup when JWT_SECRET uses dev default in prod profile")
    void testProductionStartup_FailsWithDevDefaultJwtSecret() {
        contextRunner
                .withUserConfiguration(JwtUtils.class)
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "app.jwt.secret=" + JwtUtils.DEFAULT_DEV_SECRET
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable root = getRootCause(context.getStartupFailure());
                    assertThat(root)
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("Production profile ('prod') cannot use development default JWT secret");
                });
    }

    @Test
    @DisplayName("Production: Fails startup when JWT_SECRET is less than 256 bits (32 bytes)")
    void testProductionStartup_FailsWithShortJwtSecret() {
        contextRunner
                .withUserConfiguration(JwtUtils.class)
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "app.jwt.secret=too-short-secret-key"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable root = getRootCause(context.getStartupFailure());
                    assertThat(root)
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("JWT secret is insecure: must be at least 256 bits");
                });
    }

    @Test
    @DisplayName("Production: Startup succeeds with valid strong JWT_SECRET in prod profile")
    void testProductionStartup_SucceedsWithValidConfiguration() {
        contextRunner
                .withUserConfiguration(JwtUtils.class)
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "app.jwt.secret=ProductionStrongSecretKeyMustBeAtLeast32BytesLongForSecurityCompliance123!"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(JwtUtils.class);
                });
    }

    @Test
    @DisplayName("Development: Startup succeeds with default development JWT secret")
    void testDevelopmentStartup_SucceedsWithDefaults() {
        contextRunner
                .withUserConfiguration(JwtUtils.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(JwtUtils.class);
                });
    }

    // ==========================================
    // 2. WEBSOCKET ORIGINS HARDENING TESTS
    // ==========================================

    @Test
    @DisplayName("Production: Fails startup when WS_ALLOWED_ORIGINS contains localhost in prod profile")
    void testProductionStartup_FailsWithLocalhostWebSocketOrigins() {
        contextRunner
                .withUserConfiguration(TestWebSocketConfig.class)
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "app.websocket.allowed-origins=http://localhost:3000,https://app.hostelhub.com"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable root = getRootCause(context.getStartupFailure());
                    assertThat(root)
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("cannot use localhost/127.0.0.1 in WebSocket allowed origins");
                });
    }

    @Test
    @DisplayName("Production: Fails startup when WS_ALLOWED_ORIGINS contains 127.0.0.1 in prod profile")
    void testProductionStartup_FailsWithLoopbackIpWebSocketOrigins() {
        contextRunner
                .withUserConfiguration(TestWebSocketConfig.class)
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "app.websocket.allowed-origins=http://127.0.0.1:8080"
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable root = getRootCause(context.getStartupFailure());
                    assertThat(root)
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("cannot use localhost/127.0.0.1 in WebSocket allowed origins");
                });
    }

    @Test
    @DisplayName("Production: Startup succeeds with valid HTTPS domains in prod profile")
    void testProductionStartup_SucceedsWithValidWebSocketOrigins() {
        contextRunner
                .withUserConfiguration(TestWebSocketConfig.class)
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "app.websocket.allowed-origins=https://hostelhub.com,https://app.hostelhub.com"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(WebSocketConfig.class);
                });
    }

    @Test
    @DisplayName("Development: Startup succeeds with localhost WebSocket origins in default profile")
    void testDevelopmentStartup_SucceedsWithLocalhostWebSocketOrigins() {
        contextRunner
                .withUserConfiguration(TestWebSocketConfig.class)
                .withPropertyValues(
                        "app.websocket.allowed-origins=http://localhost:3000,http://localhost:5173"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(WebSocketConfig.class);
                });
    }

    // ==========================================
    // 3. PRODUCTION PROFILE PROPERTY PLACEHOLDER TESTS
    // ==========================================

    @Test
    @DisplayName("Production: Fails when DB_URL placeholder is unresolved")
    void testProductionProperties_FailsWhenDbUrlMissing() throws IOException {
        Properties props = PropertiesLoaderUtils.loadAllProperties("application-prod.properties");
        PropertySourcesPropertyResolver resolver = new PropertySourcesPropertyResolver(new MutablePropertySources());
        assertThatThrownBy(() -> resolver.resolveRequiredPlaceholders(props.getProperty("spring.datasource.url")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Could not resolve placeholder 'DB_URL'");
    }

    @Test
    @DisplayName("Production: Fails when DB_USERNAME placeholder is unresolved")
    void testProductionProperties_FailsWhenDbUsernameMissing() throws IOException {
        Properties props = PropertiesLoaderUtils.loadAllProperties("application-prod.properties");
        PropertySourcesPropertyResolver resolver = new PropertySourcesPropertyResolver(new MutablePropertySources());
        assertThatThrownBy(() -> resolver.resolveRequiredPlaceholders(props.getProperty("spring.datasource.username")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Could not resolve placeholder 'DB_USERNAME'");
    }

    @Test
    @DisplayName("Production: Fails when DB_PASSWORD placeholder is unresolved")
    void testProductionProperties_FailsWhenDbPasswordMissing() throws IOException {
        Properties props = PropertiesLoaderUtils.loadAllProperties("application-prod.properties");
        PropertySourcesPropertyResolver resolver = new PropertySourcesPropertyResolver(new MutablePropertySources());
        assertThatThrownBy(() -> resolver.resolveRequiredPlaceholders(props.getProperty("spring.datasource.password")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Could not resolve placeholder 'DB_PASSWORD'");
    }

    @Test
    @DisplayName("Production: Fails when JWT_SECRET placeholder is unresolved")
    void testProductionProperties_FailsWhenJwtSecretMissing() throws IOException {
        Properties props = PropertiesLoaderUtils.loadAllProperties("application-prod.properties");
        PropertySourcesPropertyResolver resolver = new PropertySourcesPropertyResolver(new MutablePropertySources());
        assertThatThrownBy(() -> resolver.resolveRequiredPlaceholders(props.getProperty("app.jwt.secret")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Could not resolve placeholder 'JWT_SECRET'");
    }

    @Test
    @DisplayName("Production: Fails when WS_ALLOWED_ORIGINS placeholder is unresolved")
    void testProductionProperties_FailsWhenWsAllowedOriginsMissing() throws IOException {
        Properties props = PropertiesLoaderUtils.loadAllProperties("application-prod.properties");
        PropertySourcesPropertyResolver resolver = new PropertySourcesPropertyResolver(new MutablePropertySources());
        assertThatThrownBy(() -> resolver.resolveRequiredPlaceholders(props.getProperty("app.websocket.allowed-origins")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Could not resolve placeholder 'WS_ALLOWED_ORIGINS'");
    }

    @Test
    @DisplayName("Production: Handles PORT environment variable and falls back to 8080")
    void testProductionProperties_PortHandling() throws IOException {
        Properties props = PropertiesLoaderUtils.loadAllProperties("application-prod.properties");

        // Without PORT set: resolves default 8080
        PropertySourcesPropertyResolver resolverDefault = new PropertySourcesPropertyResolver(new MutablePropertySources());
        String defaultPort = resolverDefault.resolvePlaceholders(props.getProperty("server.port"));
        assertThat(defaultPort).isEqualTo("8080");

        // With PORT set: resolves custom port
        MockPropertySource envSource = new MockPropertySource();
        envSource.setProperty("PORT", "9090");
        MutablePropertySources propertySources = new MutablePropertySources();
        propertySources.addFirst(envSource);
        PropertySourcesPropertyResolver resolverCustom = new PropertySourcesPropertyResolver(propertySources);
        String customPort = resolverCustom.resolvePlaceholders(props.getProperty("server.port"));
        assertThat(customPort).isEqualTo("9090");
    }

    // ==========================================
    // TEST CONFIGURATION HELPER
    // ==========================================

    @Configuration
    static class TestWebSocketConfig {
        @Bean
        public WebSocketAuthChannelInterceptor dummyInterceptor() {
            return new DummyInterceptor();
        }

        @Bean
        public WebSocketConfig webSocketConfig(
                @Value("${app.websocket.allowed-origins:http://localhost:3000}") String[] origins,
                WebSocketAuthChannelInterceptor interceptor,
                Environment env) {
            return new WebSocketConfig(origins, interceptor, env);
        }
    }

    static class DummyInterceptor extends WebSocketAuthChannelInterceptor {
        public DummyInterceptor() {
            super(null, null, null, null, null, null, null);
        }
    }
}
