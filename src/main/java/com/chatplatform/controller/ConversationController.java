package com.chatplatform.controller;

import com.chatplatform.dto.ConversationResponse;
import com.chatplatform.dto.CreateConversationRequest;
import com.chatplatform.security.SecurityUtils;
import com.chatplatform.service.ConversationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/conversations")
public class ConversationController {

    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @GetMapping
    public List<ConversationResponse> list() {
        return conversationService.listForUser(SecurityUtils.currentUser().getId());
    }

    @PostMapping
    public ConversationResponse create(@Valid @RequestBody CreateConversationRequest request) {
        return conversationService.createOrGet(SecurityUtils.currentUser(), request);
    }
}
