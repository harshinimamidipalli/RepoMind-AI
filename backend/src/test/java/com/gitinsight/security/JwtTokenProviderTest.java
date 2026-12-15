package com.gitinsight.security;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokenProviderTest {

    @Test
    void generatesAndValidatesToken() {
        String secret = Base64.getEncoder().encodeToString("test-secret-at-least-32-characters-long".getBytes());
        JwtTokenProvider provider = new JwtTokenProvider(secret, 3600000);

        String token = provider.generateToken("alice");

        assertTrue(provider.validateToken(token));
        assertEquals("alice", provider.getUsernameFromJWT(token));
    }
}
