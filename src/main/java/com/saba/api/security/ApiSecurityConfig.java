package com.saba.api.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@Profile("!local")
public class ApiSecurityConfig {

    @Bean
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, ApiSecurityErrorWriter errorWriter) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(errorWriter::unauthorized)
                        .accessDeniedHandler(errorWriter::forbidden))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/order/**", "/guest-ordering/**").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/restaurants/*/menu",
                                "/api/v1/restaurants/*/hours").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/restaurants/*/tables/*/sessions",
                                "/api/v1/sessions/*/orders").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/restaurants/*/tables/*/sessions/active",
                                "/api/v1/sessions/*/orders",
                                "/api/v1/sessions/*/receipt",
                                "/api/v1/receipts/*").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer.jwt(jwt -> { })
                        .authenticationEntryPoint(errorWriter::unauthorized))
                .build();
    }
}

