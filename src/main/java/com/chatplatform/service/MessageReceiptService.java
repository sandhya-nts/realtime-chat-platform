package com.chatplatform.service;

import com.chatplatform.domain.Message;
import com.chatplatform.domain.MessageReadStatus;
import com.chatplatform.domain.ConversationMember;
import com.chatplatform.dto.MessageStatusPayload;
import com.chatplatform.repository.ConversationMemberRepository;
import com.chatplatform.repository.MessageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class MessageReceiptService {

    private final MessageRepository messageRepository;
    private final ConversationMemberRepository memberRepository;
    private final ConversationService conversationService;
    private final RealtimeService realtimeService;

    public MessageReceiptService(
            MessageRepository messageRepository,
            ConversationMemberRepository memberRepository,
            ConversationService conversationService,
            RealtimeService realtimeService
    ) {
        this.messageRepository = messageRepository;
        this.memberRepository = memberRepository;
        this.conversationService = conversationService;
        this.realtimeService = realtimeService;
    }

    @Transactional
    public void markDelivered(Long conversationId, Long recipientId) {
        conversationService.ensureMember(conversationId, recipientId);
        List<Message> pending = messageRepository
                .findByConversationIdAndSenderIdNotAndDeliveredAtIsNull(conversationId, recipientId);
        if (pending.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        messageRepository.markDelivered(conversationId, recipientId, now);
        broadcastStatuses(pending, conversationId, MessageReadStatus.DELIVERED, now, null);
    }

    @Transactional
    public void markRead(Long conversationId, Long recipientId) {
        conversationService.ensureMember(conversationId, recipientId);
        List<Message> pending = messageRepository
                .findByConversationIdAndSenderIdNotAndReadAtIsNull(conversationId, recipientId);
        if (pending.isEmpty()) {
            updateLastReadAt(conversationId, recipientId);
            return;
        }
        Instant now = Instant.now();
        messageRepository.markRead(conversationId, recipientId, now);
        broadcastStatuses(pending, conversationId, MessageReadStatus.READ, now, now);
        updateLastReadAt(conversationId, recipientId);
    }

    private void broadcastStatuses(
            List<Message> messages,
            Long conversationId,
            MessageReadStatus status,
            Instant deliveredAt,
            Instant readAt
    ) {
        List<MessageStatusPayload> updates = new ArrayList<>();
        for (Message message : messages) {
            if (deliveredAt != null) {
                message.setDeliveredAt(deliveredAt);
            }
            if (readAt != null) {
                message.setReadAt(readAt);
            }
            updates.add(MessageStatusPayload.of(
                    message.getId(),
                    conversationId,
                    message.getSenderId(),
                    status
            ));
        }
        realtimeService.broadcastMessageStatuses(updates);
    }

    private void updateLastReadAt(Long conversationId, Long userId) {
        memberRepository.findByConversationIdAndUserId(conversationId, userId)
                .ifPresent(member -> member.setLastReadAt(Instant.now()));
    }
}
