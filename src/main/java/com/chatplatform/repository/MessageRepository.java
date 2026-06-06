package com.chatplatform.repository;

import com.chatplatform.domain.Message;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface MessageRepository extends JpaRepository<Message, Long> {

    Page<Message> findByConversationIdOrderBySentAtAsc(Long conversationId, Pageable pageable);

    long countByConversationIdAndSenderIdNotAndReadAtIsNull(Long conversationId, Long userId);

    List<Message> findByConversationIdAndSenderIdNotAndDeliveredAtIsNull(Long conversationId, Long recipientId);

    List<Message> findByConversationIdAndSenderIdNotAndReadAtIsNull(Long conversationId, Long recipientId);

    @Modifying
    @Query("""
            UPDATE Message m
            SET m.deliveredAt = :now
            WHERE m.conversationId = :conversationId
              AND m.senderId <> :recipientId
              AND m.deliveredAt IS NULL
            """)
    int markDelivered(@Param("conversationId") Long conversationId,
                      @Param("recipientId") Long recipientId,
                      @Param("now") Instant now);

    @Modifying
    @Query("""
            UPDATE Message m
            SET m.deliveredAt = COALESCE(m.deliveredAt, :now),
                m.readAt = :now
            WHERE m.conversationId = :conversationId
              AND m.senderId <> :recipientId
              AND m.readAt IS NULL
            """)
    int markRead(@Param("conversationId") Long conversationId,
                 @Param("recipientId") Long recipientId,
                 @Param("now") Instant now);
}
