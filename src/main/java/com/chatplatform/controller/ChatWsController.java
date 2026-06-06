package com.chatplatform.controller;

import com.chatplatform.dto.ChatMessagePayload;
import com.chatplatform.dto.MessageResponse;
import com.chatplatform.dto.SendMessageRequest;
import com.chatplatform.dto.SignalingPayload;
import com.chatplatform.security.StompAuthChannelInterceptor.StompPrincipal;
import com.chatplatform.security.UserPrincipal;
import com.chatplatform.service.MessageReceiptService;
import com.chatplatform.service.MessageService;
import com.chatplatform.service.RealtimeService;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Controller
public class ChatWsController {

    private final MessageService messageService;
    private final MessageReceiptService messageReceiptService;
    private final RealtimeService realtimeService;

    public ChatWsController(
            MessageService messageService,
            MessageReceiptService messageReceiptService,
            RealtimeService realtimeService
    ) {
        this.messageService = messageService;
        this.messageReceiptService = messageReceiptService;
        this.realtimeService = realtimeService;
    }

    @MessageMapping("/chat.send")
    public void sendChat(@Payload WsChatRequest request, Principal principal) {
        UserPrincipal user = toUserPrincipal(principal);
        MessageResponse response = messageService.send(
                request.conversationId(),
                user.getId(),
                new SendMessageRequest(request.content())
        );
        realtimeService.broadcastChatMessage(response);
    }

    @MessageMapping("/signal")
    public void signal(
            @Payload SignalingPayload payload,
            Principal principal,
            SimpMessageHeaderAccessor accessor
    ) {
        UserPrincipal user = toUserPrincipal(principal, accessor);
        realtimeService.relaySignaling(user, payload);
    }

    @MessageMapping("/chat.delivered")
    public void markDelivered(@Payload WsConversationAction request, Principal principal) {
        messageReceiptService.markDelivered(request.conversationId(), toUserPrincipal(principal).getId());
    }

    @MessageMapping("/chat.read")
    public void markRead(@Payload WsConversationAction request, Principal principal) {
        messageReceiptService.markRead(request.conversationId(), toUserPrincipal(principal).getId());
    }

    @MessageMapping("/presence")
    @SendToUser("/queue/presence")
    public String presence(Principal principal) {
        return "online:" + principal.getName();
    }

    private UserPrincipal toUserPrincipal(Principal principal, SimpMessageHeaderAccessor accessor) {
        if (principal instanceof StompPrincipal stompPrincipal) {
            return new UserPrincipal(stompPrincipal.userId(), stompPrincipal.email(), stompPrincipal.email());
        }
        if (accessor != null && accessor.getSessionAttributes() != null) {
            Object wsUser = accessor.getSessionAttributes().get("wsUser");
            if (wsUser instanceof StompPrincipal stompPrincipal) {
                return new UserPrincipal(stompPrincipal.userId(), stompPrincipal.email(), stompPrincipal.email());
            }
        }
        throw new IllegalStateException("Not authenticated on WebSocket");
    }

    private UserPrincipal toUserPrincipal(Principal principal) {
        return toUserPrincipal(principal, null);
    }

    public record WsChatRequest(Long conversationId, String content) {
    }

    public record WsConversationAction(Long conversationId) {
    }
}
