package com.chatplatform.service;

import com.chatplatform.domain.Conversation;
import com.chatplatform.domain.ConversationMember;
import com.chatplatform.domain.ConversationType;
import com.chatplatform.domain.User;
import com.chatplatform.dto.ConversationResponse;
import com.chatplatform.dto.CreateConversationRequest;
import com.chatplatform.dto.UserResponse;
import com.chatplatform.exception.ApiException;
import com.chatplatform.repository.ConversationMemberRepository;
import com.chatplatform.repository.ConversationRepository;
import com.chatplatform.repository.MessageRepository;
import com.chatplatform.repository.UserRepository;
import com.chatplatform.security.UserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class ConversationService {

    private final ConversationRepository conversationRepository;
    private final ConversationMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final MessageRepository messageRepository;

    public ConversationService(
            ConversationRepository conversationRepository,
            ConversationMemberRepository memberRepository,
            UserRepository userRepository,
            MessageRepository messageRepository
    ) {
        this.conversationRepository = conversationRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.messageRepository = messageRepository;
    }

    @Transactional
    public ConversationResponse createOrGet(UserPrincipal current, CreateConversationRequest request) {
        if (current.getId().equals(request.otherUserId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot start conversation with yourself");
        }
        userRepository.findById(request.otherUserId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Other user not found"));

        Conversation conversation = conversationRepository
                .findDirectBetween(current.getId(), request.otherUserId())
                .orElseGet(() -> createDirectConversation(current.getId(), request.otherUserId()));

        return toResponse(conversation, current.getId());
    }

    public List<ConversationResponse> listForUser(Long userId) {
        return conversationRepository.findAllForUser(userId).stream()
                .map(conversation -> toResponse(conversation, userId))
                .toList();
    }

    public void ensureMember(Long conversationId, Long userId) {
        if (!memberRepository.existsByConversationIdAndUserId(conversationId, userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Not a member of this conversation");
        }
    }

    public List<Long> memberUserIds(Long conversationId) {
        return memberRepository.findByConversationId(conversationId).stream()
                .map(ConversationMember::getUserId)
                .toList();
    }

    private Conversation createDirectConversation(Long userId1, Long userId2) {
        Conversation conversation = new Conversation();
        conversation.setType(ConversationType.DIRECT);
        conversationRepository.save(conversation);

        addMember(conversation.getId(), userId1);
        addMember(conversation.getId(), userId2);
        return conversation;
    }

    private void addMember(Long conversationId, Long userId) {
        ConversationMember member = new ConversationMember();
        member.setConversationId(conversationId);
        member.setUserId(userId);
        memberRepository.save(member);
    }

    private ConversationResponse toResponse(Conversation conversation, Long viewerId) {
        List<UserResponse> members = new ArrayList<>();
        for (ConversationMember member : memberRepository.findByConversationId(conversation.getId())) {
            User user = userRepository.findById(member.getUserId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Member user not found"));
            members.add(UserResponse.from(user));
        }
        long unreadCount = messageRepository.countByConversationIdAndSenderIdNotAndReadAtIsNull(
                conversation.getId(),
                viewerId
        );
        return ConversationResponse.of(conversation, members, unreadCount);
    }
}
