package com.chatplatform.dto;

import com.chatplatform.domain.Message;
import com.chatplatform.domain.MessageReadStatus;
import com.chatplatform.domain.MessageType;

import java.time.Instant;

public record MessageResponse(
        Long id,
        Long conversationId,
        Long senderId,
        String senderDisplayName,
        String content,
        MessageType messageType,
        Instant sentAt,
        MessageReadStatus readStatus
) {
    public static MessageResponse from(Message message, String senderDisplayName, Long viewerId) {
        return new MessageResponse(
                message.getId(),
                message.getConversationId(),
                message.getSenderId(),
                senderDisplayName,
                message.getContent(),
                message.getMessageType(),
                message.getSentAt(),
                readStatusForViewer(message, viewerId)
        );
    }

    static MessageReadStatus readStatusForViewer(Message message, Long viewerId) {
        if (!message.getSenderId().equals(viewerId)) {
            return null;
        }
        if (message.getReadAt() != null) {
            return MessageReadStatus.READ;
        }
        if (message.getDeliveredAt() != null) {
            return MessageReadStatus.DELIVERED;
        }
        return MessageReadStatus.SENT;
    }
}
