package com.coursework.paymentgateway.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/api/v1/callback",
            "/api/v1/banks",
            "/api/v1/payment-methods",
            "/actuator/health",
            "/",
            "/index.html",
            "/js/",
            "/css/"
    );

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, ApiKeyFilter apiKeyFilter) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .addFilterBefore(apiKeyFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public ApiKeyFilter apiKeyFilter(@Value("${gateway.api-key}") String apiKey) {
        return new ApiKeyFilter(apiKey);
    }

    @Slf4j
    @RequiredArgsConstructor
    public static class ApiKeyFilter extends OncePerRequestFilter {

        private final String expectedApiKey;

        @Override
        protected void doFilterInternal(HttpServletRequest request,
                                        HttpServletResponse response,
                                        FilterChain chain) throws ServletException, IOException {
            String path = request.getRequestURI();

            boolean isPublic = PUBLIC_PATHS.stream().anyMatch(p ->
                    (p.length() > 1 && p.endsWith("/")) ? path.startsWith(p) : path.equals(p));

            if (isPublic) {
                chain.doFilter(request, response);
                return;
            }

            String key = request.getHeader("X-Api-Key");
            if (key == null || !key.equals(expectedApiKey)) {
                log.warn("Unauthorized: {}", path);
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json");
                response.getWriter().write("{\"error\":\"Unauthorized\",\"message\":\"Missing or invalid X-Api-Key\"}");
                return;
            }

            chain.doFilter(request, response);
        }
    }
}