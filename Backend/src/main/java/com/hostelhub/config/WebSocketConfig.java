package com.hostelhub.config;

import com.hostelhub.security.WebSocketAuthChannelInterceptor;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import java.util.Arrays;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final String[] allowedOrigins;
    private final WebSocketAuthChannelInterceptor authChannelInterceptor;
    private final Environment environment;

    public WebSocketConfig(
            @Value("${app.websocket.allowed-origins:http://localhost:3000,http://localhost:5173,http://localhost:8080,http://127.0.0.1:3000,http://127.0.0.1:5173,http://127.0.0.1:8080}") String[] allowedOrigins,
            WebSocketAuthChannelInterceptor authChannelInterceptor,
            Environment environment) {
        this.allowedOrigins = allowedOrigins;
        this.authChannelInterceptor = authChannelInterceptor;
        this.environment = environment;
    }

    @PostConstruct
    public void validateOrigins() {
        if (allowedOrigins == null || allowedOrigins.length == 0) {
            throw new IllegalStateException("WebSocket allowed origins must be configured.");
        }

        boolean isProd = environment != null && Arrays.asList(environment.getActiveProfiles()).contains("prod");
        if (isProd) {
            for (String origin : allowedOrigins) {
                String trimmed = origin.trim().toLowerCase();
                if (trimmed.isEmpty() || trimmed.contains("localhost") || trimmed.contains("127.0.0.1")) {
                    throw new IllegalStateException("Production profile ('prod') cannot use localhost/127.0.0.1 in WebSocket allowed origins: " + origin);
                }
            }
        }
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // In-memory simple broker for broadcasting to topics and point-to-point queues
        registry.enableSimpleBroker("/topic", "/queue");
        // Application destination prefix for client-to-server messages routed to @MessageMapping handlers
        registry.setApplicationDestinationPrefixes("/app");
        // User destination prefix for point-to-point / user-specific queues (e.g. /user/queue/errors)
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Primary STOMP endpoint with SockJS fallback support
        registry.addEndpoint("/ws")
                .setAllowedOrigins(allowedOrigins)
                .withSockJS();

        // Native STOMP over WebSocket endpoint without SockJS
        registry.addEndpoint("/ws")
                .setAllowedOrigins(allowedOrigins);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        // Register authentication and subscription authorization interceptor on inbound STOMP channel
        registration.interceptors(authChannelInterceptor);
    }
}
