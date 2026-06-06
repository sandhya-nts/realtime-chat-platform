package com.chatplatform.dto;

public record SignalingPayload(
        String type,
        Long callId,
        Long conversationId,
        Long fromUserId,
        Long toUserId,
        Object payload
) {
}
