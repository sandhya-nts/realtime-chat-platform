package com.chatplatform.repository;

import com.chatplatform.domain.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    @Query("""
            SELECT c FROM Conversation c
            WHERE c.id IN (
                SELECT cm.conversationId FROM ConversationMember cm WHERE cm.userId = :userId
            )
            ORDER BY c.createdAt DESC
            """)
    List<Conversation> findAllForUser(@Param("userId") Long userId);

    @Query("""
            SELECT c FROM Conversation c
            WHERE c.type = com.chatplatform.domain.ConversationType.DIRECT
            AND (
                SELECT COUNT(cm) FROM ConversationMember cm
                WHERE cm.conversationId = c.id AND cm.userId IN (:userId1, :userId2)
            ) = 2
            AND (
                SELECT COUNT(cm) FROM ConversationMember cm WHERE cm.conversationId = c.id
            ) = 2
            """)
    Optional<Conversation> findDirectBetween(@Param("userId1") Long userId1, @Param("userId2") Long userId2);
}
