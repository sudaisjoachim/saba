package com.saba.api.security;

import com.saba.api.domain.entity.DiningTable;
import com.saba.api.exception.InvalidGuestCredentialException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

@Service
public class TableQrCredentialService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int TOKEN_BYTES = 32;

    public String createNextCredential(DiningTable table) {
        int nextVersion = Math.addExact(table.getQrTokenVersion(), 1);
        byte[] randomToken = new byte[TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(randomToken);
        String credential = "v" + nextVersion + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(randomToken);
        table.rotateQrToken(hash(credential));
        return credential;
    }

    public void requireValid(DiningTable table, String credential) {
        if (credential == null || credential.length() > 128 || table.getQrTokenHash() == null) {
            throw new InvalidGuestCredentialException();
        }
        int separator = credential.indexOf('.');
        if (separator < 2 || separator != credential.lastIndexOf('.')) {
            throw new InvalidGuestCredentialException();
        }
        int version;
        try {
            if (credential.charAt(0) != 'v') {
                throw new NumberFormatException();
            }
            version = Integer.parseInt(credential.substring(1, separator));
        } catch (NumberFormatException exception) {
            throw new InvalidGuestCredentialException();
        }
        if (version != table.getQrTokenVersion() || version < 2) {
            throw new InvalidGuestCredentialException();
        }
        byte[] randomToken;
        try {
            randomToken = Base64.getUrlDecoder().decode(credential.substring(separator + 1));
        } catch (IllegalArgumentException exception) {
            throw new InvalidGuestCredentialException();
        }
        if (randomToken.length != TOKEN_BYTES
                || !MessageDigest.isEqual(table.getQrTokenHash(), hash(credential))) {
            throw new InvalidGuestCredentialException();
        }
    }

    public byte[] verifierFor(String credential) {
        if (credential == null || credential.length() > 128) {
            throw new InvalidGuestCredentialException();
        }
        return hash(credential);
    }

    private byte[] hash(String credential) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(credential.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }
}

