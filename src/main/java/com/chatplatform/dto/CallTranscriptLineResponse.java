package com.chatplatform.dto;

import com.chatplatform.domain.CallTranscriptLine;

import java.time.Instant;

public record CallTranscriptLineResponse(
        Long id,
        Long speakerId,
        String speakerDisplayName,
        String content,
        Instant spokenAt
) {
    public static CallTranscriptLineResponse from(CallTranscriptLine line, String speakerDisplayName) {
        return new CallTranscriptLineResponse(
                line.getId(),
                line.getSpeakerId(),
                speakerDisplayName,
                line.getContent(),
                line.getSpokenAt()
        );
    }
}
