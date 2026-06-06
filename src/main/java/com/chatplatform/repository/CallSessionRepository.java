package com.chatplatform.repository;

import com.chatplatform.domain.CallSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CallSessionRepository extends JpaRepository<CallSession, Long> {

    List<CallSession> findByConversationIdOrderByCreatedAtDesc(Long conversationId);
}
