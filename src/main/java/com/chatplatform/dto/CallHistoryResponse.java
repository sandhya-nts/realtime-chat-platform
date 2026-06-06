package com.chatplatform.dto;

import com.chatplatform.domain.CallSession;
import com.chatplatform.domain.CallStatus;

import java.time.Duration;
import java.time.Instant;

public record CallHistoryResponse(
        Long id,
        Long conversationId,
        Long callerId,
        Long calleeId,
        String otherPartyName,
        boolean outgoing,
        boolean videoCall,
        CallStatus status,
        Instant startedAt,
        Instant endedAt,
        Instant createdAt,
        Long durationSeconds,
        int transcriptLineCount,
        String transcriptPreview
) {
    public static CallHistoryResponse from(
            CallSession session,
            Long viewerId,
            String otherPartyName,
            int transcriptLineCount,
            String transcriptPreview
    ) {
        boolean outgoing = session.getCallerId().equals(viewerId);
        Long durationSeconds = null;
        if (session.getStartedAt() != null && session.getEndedAt() != null) {
            durationSeconds = Duration.between(session.getStartedAt(), session.getEndedAt()).getSeconds();
        }
        return new CallHistoryResponse(
                session.getId(),
                session.getConversationId(),
                session.getCallerId(),
                session.getCalleeId(),
                otherPartyName,
                outgoing,
                session.isVideoCall(),
                session.getStatus(),
                session.getStartedAt(),
                session.getEndedAt(),
                session.getCreatedAt(),
                durationSeconds,
                transcriptLineCount,
                transcriptPreview
        );
    }
}
