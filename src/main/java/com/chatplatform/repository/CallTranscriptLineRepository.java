package com.chatplatform.repository;

import com.chatplatform.domain.CallTranscriptLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CallTranscriptLineRepository extends JpaRepository<CallTranscriptLine, Long> {

    List<CallTranscriptLine> findByCallSessionIdOrderBySpokenAtAsc(Long callSessionId);

    long countByCallSessionId(Long callSessionId);

    CallTranscriptLine findFirstByCallSessionIdOrderBySpokenAtDesc(Long callSessionId);
}
