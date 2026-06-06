package com.chatplatform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddTranscriptLineRequest(
        @NotBlank @Size(max = 4000) String content
) {
}
