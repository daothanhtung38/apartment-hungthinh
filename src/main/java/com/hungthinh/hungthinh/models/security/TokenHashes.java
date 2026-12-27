package com.hungthinh.hungthinh.models.security;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

public final class TokenHashes {
    private static final SecureRandom RANDOM = new SecureRandom();
    private TokenHashes() {}
    public static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
    public static String sha256(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
