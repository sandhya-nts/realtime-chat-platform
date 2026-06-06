package com.chatplatform.controller;

import com.chatplatform.dto.AddTranscriptLineRequest;
import com.chatplatform.dto.CallDetailResponse;
import com.chatplatform.dto.CallHistoryResponse;
import com.chatplatform.dto.CallTranscriptLineResponse;
import com.chatplatform.security.SecurityUtils;
import com.chatplatform.service.CallService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/conversations/{conversationId}/calls")
public class CallController {

    private final CallService callService;

    public CallController(CallService callService) {
        this.callService = callService;
    }

    @GetMapping
    public List<CallHistoryResponse> history(@PathVariable Long conversationId) {
        return callService.history(conversationId, SecurityUtils.currentUser().getId());
    }

    @GetMapping("/{callId}")
    public CallDetailResponse detail(
            @PathVariable Long conversationId,
            @PathVariable Long callId
    ) {
        return callService.getCallDetail(conversationId, callId, SecurityUtils.currentUser().getId());
    }

    @PostMapping("/{callId}/transcript")
    public CallTranscriptLineResponse addTranscriptLine(
            @PathVariable Long conversationId,
            @PathVariable Long callId,
            @Valid @RequestBody AddTranscriptLineRequest request
    ) {
        return callService.addTranscriptLine(callId, SecurityUtils.currentUser().getId(), request);
    }
}
