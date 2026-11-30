package com.hostelhub.config;

import com.hostelhub.security.CustomAccessDeniedHandler;
import com.hostelhub.security.JwtAuthEntryPoint;
import com.hostelhub.security.JwtAuthenticationFilter;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthEntryPoint unauthorizedHandler;
    private final CustomAccessDeniedHandler accessDeniedHandler;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final String[] allowedOrigins;
    private final Environment environment;

    public SecurityConfig(
            JwtAuthEntryPoint unauthorizedHandler,
            CustomAccessDeniedHandler accessDeniedHandler,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            @Value("${app.cors.allowed-origins:http://localhost:3000,http://localhost:5173,http://localhost:8080,http://127.0.0.1:3000,http://127.0.0.1:5173,http://127.0.0.1:8080}") String[] allowedOrigins,
            Environment environment) {
        this.unauthorizedHandler = unauthorizedHandler;
        this.accessDeniedHandler = accessDeniedHandler;
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.allowedOrigins = allowedOrigins;
        this.environment = environment;
    }

    @PostConstruct
    public void validateCorsOrigins() {
        if (allowedOrigins == null || allowedOrigins.length == 0) {
            throw new IllegalStateException("CORS allowed origins must be configured.");
        }

        boolean isProd = environment != null && Arrays.asList(environment.getActiveProfiles()).contains("prod");
        if (isProd) {
            for (String origin : allowedOrigins) {
                String trimmed = origin.trim().toLowerCase();
                if (trimmed.isEmpty() || trimmed.contains("localhost") || trimmed.contains("127.0.0.1")) {
                    throw new IllegalStateException("Production profile ('prod') cannot use localhost/127.0.0.1 in CORS allowed origins: " + origin);
                }
            }
        }
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        List<String> origins = Arrays.stream(allowedOrigins)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();

        // Exact permitted frontend origins (no wildcards)
        configuration.setAllowedOrigins(origins);

        // Permitted HTTP methods
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD"));

        // Permitted headers
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Origin", "X-Requested-With"));

        // Allow credentials with explicit origins
        configuration.setAllowCredentials(true);

        // Preflight cache duration
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf.disable())
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(unauthorizedHandler)
                        .accessDeniedHandler(accessDeniedHandler)
                )
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .authorizeHttpRequests(auth -> auth
                        // Permit CORS preflight OPTIONS requests unconditionally
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                        // Public endpoints
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers("/ws", "/ws/**").permitAll()
                        
                        // Complaint Role-based endpoints
                        .requestMatchers(HttpMethod.PATCH, "/api/complaints/*/assign/*").hasAnyRole("WARDEN", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/complaints/*/priority").hasAnyRole("WARDEN", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/complaints/*/status").hasAnyRole("WARDEN", "ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/complaints/**").hasAnyRole("WARDEN", "ADMIN")
                        .requestMatchers("/api/complaints/**").hasAnyRole("STUDENT", "WARDEN", "ADMIN")

                        // Announcement endpoints
                        .requestMatchers(HttpMethod.POST, "/api/groups/*/announcements").hasAnyRole("WARDEN", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/groups/*/announcements").hasAnyRole("STUDENT", "WARDEN", "ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/announcements/**").hasAnyRole("WARDEN", "ADMIN")
                        .requestMatchers("/api/announcements/**").hasAnyRole("STUDENT", "WARDEN", "ADMIN")

                        // Group & Membership management endpoints
                        .requestMatchers(HttpMethod.POST, "/api/groups/*/members/*").hasAnyRole("WARDEN", "ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/groups/*/members/*").hasAnyRole("WARDEN", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/groups/**").hasAnyRole("WARDEN", "ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/groups/**").hasAnyRole("WARDEN", "ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/groups/**").hasAnyRole("WARDEN", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/groups/**").hasAnyRole("STUDENT", "WARDEN", "ADMIN")
                        
                        // User Group endpoints
                        .requestMatchers("/api/users/**").hasAnyRole("STUDENT", "WARDEN", "ADMIN")

                        // Conversation & Messaging endpoints
                        .requestMatchers("/api/conversations/**").hasAnyRole("STUDENT", "WARDEN", "ADMIN")
                        
                        .anyRequest().authenticated()
                );

        http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
