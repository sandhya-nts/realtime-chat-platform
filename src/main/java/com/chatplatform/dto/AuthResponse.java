package com.chatplatform.dto;

public record AuthResponse(
        String token,
        UserResponse user
) {
}
