package com.chatplatform.dto;

import java.util.List;

public record CallDetailResponse(
        CallHistoryResponse summary,
        List<CallTranscriptLineResponse> transcript
) {
}
