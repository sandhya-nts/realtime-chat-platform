package com.chatplatform.dto;

import com.chatplatform.domain.MessageReadStatus;

public record MessageStatusPayload(
        String type,
        Long messageId,
        Long conversationId,
        Long senderId,
        MessageReadStatus status
) {
    public static final String TYPE = "MESSAGE_STATUS";

    public static MessageStatusPayload of(
            Long messageId,
            Long conversationId,
            Long senderId,
            MessageReadStatus status
    ) {
        return new MessageStatusPayload(TYPE, messageId, conversationId, senderId, status);
    }
}
