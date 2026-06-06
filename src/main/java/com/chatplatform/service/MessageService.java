package com.chatplatform.service;

import com.chatplatform.domain.Message;
import com.chatplatform.domain.MessageType;
import com.chatplatform.domain.User;
import com.chatplatform.dto.MessageResponse;
import com.chatplatform.dto.SendMessageRequest;
import com.chatplatform.exception.ApiException;
import com.chatplatform.repository.MessageRepository;
import com.chatplatform.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MessageService {

    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final ConversationService conversationService;

    public MessageService(
            MessageRepository messageRepository,
            UserRepository userRepository,
            ConversationService conversationService
    ) {
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
        this.conversationService = conversationService;
    }

    @Transactional
    public MessageResponse send(Long conversationId, Long senderId, SendMessageRequest request) {
        conversationService.ensureMember(conversationId, senderId);
        Message message = new Message();
        message.setConversationId(conversationId);
        message.setSenderId(senderId);
        message.setContent(request.content());
        message.setMessageType(MessageType.TEXT);
        messageRepository.save(message);
        return toResponse(message, senderId);
    }

    public Page<MessageResponse> history(Long conversationId, Long userId, int page, int size) {
        conversationService.ensureMember(conversationId, userId);
        Pageable pageable = PageRequest.of(page, size);
        return messageRepository.findByConversationIdOrderBySentAtAsc(conversationId, pageable)
                .map(message -> toResponse(message, userId));
    }

    public MessageResponse toResponse(Message message, Long viewerId) {
        User sender = userRepository.findById(message.getSenderId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Sender not found"));
        return MessageResponse.from(message, sender.getDisplayName(), viewerId);
    }
}
