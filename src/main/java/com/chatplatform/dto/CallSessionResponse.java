package com.chatplatform.dto;

import com.chatplatform.domain.CallSession;
import com.chatplatform.domain.CallStatus;

import java.time.Instant;

public record CallSessionResponse(
        Long id,
        Long conversationId,
        Long callerId,
        Long calleeId,
        CallStatus status,
        boolean videoCall,
        Instant startedAt,
        Instant endedAt,
        Instant createdAt
) {
    public static CallSessionResponse from(CallSession session) {
        return new CallSessionResponse(
                session.getId(),
                session.getConversationId(),
                session.getCallerId(),
                session.getCalleeId(),
                session.getStatus(),
                session.isVideoCall(),
                session.getStartedAt(),
                session.getEndedAt(),
                session.getCreatedAt()
        );
    }
}
