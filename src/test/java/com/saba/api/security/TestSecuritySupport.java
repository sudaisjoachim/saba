package com.saba.api.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class TestSecuritySupport {

    private static final SecureRandom RANDOM = new SecureRandom();

    private TestSecuritySupport() {
    }

    public static String provisionTableToken(JdbcTemplate jdbcTemplate, UUID tableId) {
        Integer currentVersion = jdbcTemplate.queryForObject(
                "SELECT qr_token_version FROM dining_tables WHERE id = ?", Integer.class, tableId
        );
        int nextVersion = currentVersion + 1;
        byte[] randomToken = new byte[32];
        RANDOM.nextBytes(randomToken);
        String token = "v" + nextVersion + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(randomToken);
        try {
            byte[] verifier = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            jdbcTemplate.update(
                    "UPDATE dining_tables SET qr_token_version = ?, qr_token_hash = ? WHERE id = ?",
                    nextVersion,
                    verifier,
                    tableId
            );
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to provision test table QR token.", exception);
        }
        return token;
    }

    public static RequestPostProcessor staff(UUID restaurantId, String... roles) {
        return SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(jwt -> jwt.subject(UUID.randomUUID().toString())
                        .claim("restaurant_roles", Map.of(restaurantId.toString(), List.of(roles))));
    }
}

