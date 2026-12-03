package com.open.spring.security;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RegexRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.open.spring.security.permissions.PermissionAuthorizationManager;
import com.open.spring.security.permissions.PermissionPolicy;

import jakarta.servlet.http.HttpServletResponse;


/*
 * THIS FILE IS IMPORTANT
 * 
 * API Security Configuration
 * 
 * This file configures security for all API endpoints (/api/**) and the JWT authentication endpoint (/authenticate).
 * It uses JWT token-based authentication with stateless sessions.
 * 
 * Key Configuration:
 * - Order(1): This filter chain is processed FIRST before MvcSecurityConfig
 * - Security Matcher: Only handles requests to /api/** and /authenticate
 * - Authentication: Uses JWT tokens via JwtRequestFilter
 * - CSRF: Disabled (standard for stateless JWT APIs)
 * - CORS: Enabled with custom headers for cross-origin requests
 * - Rate Limiting: Applied via RateLimitFilter to prevent abuse
 * 
 * Endpoint Access Levels:
 * Who may make each request is written in src/main/resources/permissions.json, one flat list per
 * level (public, member, staff, admin), and enforced by PermissionAuthorizationManager. It is the
 * same file format as the Flask backend's permissions.json. A request that file does not list is
 * refused for everyone, so a new route is never open by accident: add it to the right list.
 * Rules about one record (only the creator may edit it) stay in the controller, and a method's own
 * @PreAuthorize still applies on top.
 * 
 * IMPORTANT: 
 * - Keep authentication + account creation endpoints in the public list
 * - For MVC endpoint security (form-based login), see MvcSecurityConfig.java
 * 
 * Filter Chain Order:
 * 1. JwtRequestFilter - JWT token validation
 * 2. RateLimitFilter - Rate limiting (per user when logged in, per IP otherwise)
 * 3. Standard Spring Security filters
 */

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Value("${kit.cors-origins}")
    private String[] corsOrigins;

    @Autowired
    private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;

    @Autowired
    private JwtRequestFilter jwtRequestFilter;

    @Autowired
    private RateLimitFilter rateLimitFilter;

    @Bean
    @Order(1)
    public SecurityFilterChain apiSecurityFilterChain(HttpSecurity http,
            PermissionAuthorizationManager permissionAuthorizationManager) throws Exception {

        http
            .securityMatcher(new OrRequestMatcher(
                new RegexRequestMatcher("^/api(?:/.*)?$", null),
                new RegexRequestMatcher("^/authenticate$", null)
            ))
                
                .cors(Customizer.withDefaults())

                // JWT related configuration
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // STATELESS stops Spring storing a SecurityContext, but it does not stop the
                // request cache from creating a session to remember "where the user was going".
                // On an API chain there is nowhere to go back to, so disable it outright.
                .requestCache(cache -> cache.disable())
                // Who may make each request is in permissions.json, not here: see PermissionPolicy.
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/api/**", "/authenticate").permitAll()  // CORS preflight
                        .anyRequest().access(permissionAuthorizationManager)
                )
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            response.setContentType("application/json");
                            response.setCharacterEncoding("UTF-8");
                            // A request that permissions.json does not list says which entry to add.
                            Object why = request.getAttribute(PermissionAuthorizationManager.REFUSAL);
                            Map<String, String> body = new LinkedHashMap<>();
                            body.put("error", "Forbidden");
                            body.put("message", why instanceof String text ? text : "You do not have permission to access this resource.");
                            response.getWriter().write(new ObjectMapper().writeValueAsString(body));
                            response.getWriter().flush();
                        }))


                // Session related configuration
                .addFilterBefore(jwtRequestFilter, UsernamePasswordAuthenticationFilter.class)
                // Rate limit after the JWT filter so logged-in users are limited per user, not per IP
                .addFilterAfter(rateLimitFilter, JwtRequestFilter.class);

        return http.build();
    }

    /** Decides every API request from permissions.json. Startup fails, naming each problem, if the file is unusable. */
    @Bean
    public PermissionAuthorizationManager permissionAuthorizationManager() {
        return new PermissionAuthorizationManager(PermissionPolicy.load());
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowCredentials(true);
        // CORS_ORIGINS (kit.cors-origins), comma-separated
        for (String origin : corsOrigins) {
            if (!origin.isBlank()) {
                configuration.addAllowedOriginPattern(origin.trim());
            }
        }
        configuration.addAllowedHeader("*");
        configuration.addAllowedMethod("*");
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

}