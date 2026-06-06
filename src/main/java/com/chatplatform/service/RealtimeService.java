package com.chatplatform.service;

import com.chatplatform.domain.CallSession;
import com.chatplatform.dto.CallSessionResponse;
import com.chatplatform.dto.ChatMessagePayload;
import com.chatplatform.dto.MessageResponse;
import com.chatplatform.dto.MessageStatusPayload;
import com.chatplatform.dto.SignalingPayload;
import com.chatplatform.security.UserPrincipal;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RealtimeService {

    private final SimpMessagingTemplate messagingTemplate;
    private final ConversationService conversationService;
    private final CallService callService;

    public RealtimeService(
            SimpMessagingTemplate messagingTemplate,
            ConversationService conversationService,
            CallService callService
    ) {
        this.messagingTemplate = messagingTemplate;
        this.conversationService = conversationService;
        this.callService = callService;
    }

    public void broadcastChatMessage(MessageResponse message) {
        messagingTemplate.convertAndSend(
                "/topic/conversation." + message.conversationId(),
                ChatMessagePayload.from(message)
        );
    }

    public void broadcastMessageStatuses(List<MessageStatusPayload> updates) {
        for (MessageStatusPayload update : updates) {
            messagingTemplate.convertAndSend(
                    "/topic/conversation." + update.conversationId(),
                    update
            );
            messagingTemplate.convertAndSendToUser(
                    String.valueOf(update.senderId()),
                    "/queue/receipts",
                    update
            );
        }
    }

    public void sendToUser(Long userId, SignalingPayload payload) {
        messagingTemplate.convertAndSendToUser(
                String.valueOf(userId),
                "/queue/signals",
                payload
        );
    }

    private void sendCallSignal(Long conversationId, Long targetUserId, SignalingPayload payload) {
        sendToUser(targetUserId, payload);
    }

    public void relaySignaling(UserPrincipal from, SignalingPayload incoming) {
        switch (incoming.type()) {
            case "CALL_INVITE" -> handleCallInvite(from, incoming);
            case "CALL_ACCEPT", "CALL_REJECT", "CALL_END",
                 "RTC_OFFER", "RTC_ANSWER", "RTC_ICE" -> relayToPeer(from, incoming);
            default -> throw new IllegalArgumentException("Unknown signaling type: " + incoming.type());
        }
    }

    private void handleCallInvite(UserPrincipal from, SignalingPayload incoming) {
        conversationService.ensureMember(incoming.conversationId(), from.getId());
        Long calleeId = incoming.toUserId();
        conversationService.ensureMember(incoming.conversationId(), calleeId);

        CallSessionResponse call = callService.initiate(
                incoming.conversationId(),
                from.getId(),
                calleeId,
                isVideoInvite(incoming.payload())
        );
        Map<String, Object> invitePayload = buildInvitePayload(incoming, call);
        SignalingPayload toCallee = new SignalingPayload(
                "CALL_INVITE",
                call.id(),
                call.conversationId(),
                from.getId(),
                calleeId,
                invitePayload
        );
        SignalingPayload toCaller = new SignalingPayload(
                "CALL_INVITE",
                call.id(),
                call.conversationId(),
                from.getId(),
                from.getId(),
                invitePayload
        );
        sendCallSignal(incoming.conversationId(), calleeId, toCallee);
        sendCallSignal(incoming.conversationId(), from.getId(), toCaller);
    }

    private Map<String, Object> buildInvitePayload(SignalingPayload incoming, CallSessionResponse call) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("call", call);
        payload.put("video", isVideoInvite(incoming.payload()));
        return payload;
    }

    private boolean isVideoInvite(Object payload) {
        if (!(payload instanceof Map<?, ?> map)) {
            return false;
        }
        Object video = map.get("video");
        return Boolean.TRUE.equals(video) || "true".equalsIgnoreCase(String.valueOf(video));
    }

    private void relayToPeer(UserPrincipal from, SignalingPayload incoming) {
        if (incoming.callId() != null) {
            CallSession session = callService.getCall(incoming.callId());
            callService.ensureParticipant(session, from.getId());
        }
        Long targetUserId = incoming.toUserId();
        if (targetUserId == null) {
            throw new IllegalArgumentException("toUserId is required");
        }
        SignalingPayload outbound = new SignalingPayload(
                incoming.type(),
                incoming.callId(),
                incoming.conversationId(),
                from.getId(),
                targetUserId,
                incoming.payload()
        );
        sendCallSignal(incoming.conversationId(), targetUserId, outbound);

        if ("CALL_ACCEPT".equals(incoming.type())) {
            callService.accept(incoming.callId(), from.getId());
        } else if ("CALL_REJECT".equals(incoming.type())) {
            callService.reject(incoming.callId(), from.getId());
        } else if ("CALL_END".equals(incoming.type())) {
            callService.end(incoming.callId(), from.getId());
        }
    }
}
