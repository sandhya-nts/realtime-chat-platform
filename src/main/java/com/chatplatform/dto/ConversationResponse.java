package com.chatplatform.dto;

import com.chatplatform.domain.Conversation;
import com.chatplatform.domain.ConversationType;

import java.time.Instant;
import java.util.List;

public record ConversationResponse(
        Long id,
        ConversationType type,
        Instant createdAt,
        List<UserResponse> members,
        long unreadCount
) {
    public static ConversationResponse of(Conversation conversation, List<UserResponse> members, long unreadCount) {
        return new ConversationResponse(
                conversation.getId(),
                conversation.getType(),
                conversation.getCreatedAt(),
                members,
                unreadCount
        );
    }
}
