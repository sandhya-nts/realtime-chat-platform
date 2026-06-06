package com.chatplatform.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "chat.jwt")
public record JwtProperties(String secret, long expirationMs) {
}
