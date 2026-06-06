package com.chatplatform;

import com.chatplatform.config.JwtProperties;
import com.chatplatform.security.JwtService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatPlatformApplicationTests {

    @Test
    void jwtRoundTrip() {
        JwtService jwtService = new JwtService(new JwtProperties(
                "test-secret-key-with-at-least-32-characters",
                3600000
        ));
        String token = jwtService.generateToken(42L, "user@example.com");
        assertTrue(jwtService.isValid(token));
        assertEquals(42L, jwtService.extractUserId(token));
        assertEquals("user@example.com", jwtService.extractEmail(token));
    }
}
