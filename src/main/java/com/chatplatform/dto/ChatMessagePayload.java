package com.chatplatform.dto;

import com.chatplatform.domain.MessageReadStatus;
import com.chatplatform.domain.MessageType;

import java.time.Instant;

public record ChatMessagePayload(
        String type,
        Long id,
        Long conversationId,
        Long senderId,
        String senderDisplayName,
        String content,
        MessageType messageType,
        Instant sentAt,
        MessageReadStatus readStatus
) {
    public static final String TYPE = "CHAT_MESSAGE";

    public static ChatMessagePayload from(MessageResponse message) {
        return new ChatMessagePayload(
                TYPE,
                message.id(),
                message.conversationId(),
                message.senderId(),
                message.senderDisplayName(),
                message.content(),
                message.messageType(),
                message.sentAt(),
                message.readStatus()
        );
    }
}
