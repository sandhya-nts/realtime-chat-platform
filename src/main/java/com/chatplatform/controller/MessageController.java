package com.chatplatform.controller;

import com.chatplatform.dto.MessageResponse;
import com.chatplatform.dto.SendMessageRequest;
import com.chatplatform.security.SecurityUtils;
import com.chatplatform.service.MessageService;
import com.chatplatform.service.RealtimeService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/conversations/{conversationId}/messages")
public class MessageController {

    private final MessageService messageService;
    private final RealtimeService realtimeService;

    public MessageController(MessageService messageService, RealtimeService realtimeService) {
        this.messageService = messageService;
        this.realtimeService = realtimeService;
    }

    @GetMapping
    public Page<MessageResponse> history(
            @PathVariable Long conversationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        return messageService.history(conversationId, SecurityUtils.currentUser().getId(), page, size);
    }

    @PostMapping
    public MessageResponse send(
            @PathVariable Long conversationId,
            @Valid @RequestBody SendMessageRequest request
    ) {
        MessageResponse response = messageService.send(
                conversationId,
                SecurityUtils.currentUser().getId(),
                request
        );
        realtimeService.broadcastChatMessage(response);
        return response;
    }
}
