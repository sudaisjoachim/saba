package com.saba.api.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.HttpMethod;

@Configuration
@Profile("local")
public class LocalSecurityConfig {

    @Bean
    SecurityFilterChain localSecurityFilterChain(HttpSecurity http, ApiSecurityErrorWriter errorWriter) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/order/**", "/guest-ordering/**").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/restaurants/*/menu",
                                "/api/v1/restaurants/*/hours").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/restaurants/*/tables/*/sessions").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/restaurants/*/tables/*/sessions/active",
                                "/api/v1/sessions/*/orders",
                                "/api/v1/sessions/*/checkout",
                                "/api/v1/sessions/*/receipt",
                                "/api/v1/receipts/*").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/sessions/*/orders").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(errorWriter::unauthorized)
                        .accessDeniedHandler(errorWriter::forbidden))
                .build();
    }
}