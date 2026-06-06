package com.chatplatform.service;

import com.chatplatform.domain.CallSession;
import com.chatplatform.domain.CallStatus;
import com.chatplatform.domain.CallTranscriptLine;
import com.chatplatform.domain.User;
import com.chatplatform.dto.AddTranscriptLineRequest;
import com.chatplatform.dto.CallDetailResponse;
import com.chatplatform.dto.CallHistoryResponse;
import com.chatplatform.dto.CallSessionResponse;
import com.chatplatform.dto.CallTranscriptLineResponse;
import com.chatplatform.exception.ApiException;
import com.chatplatform.repository.CallSessionRepository;
import com.chatplatform.repository.CallTranscriptLineRepository;
import com.chatplatform.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class CallService {

    private final CallSessionRepository callSessionRepository;
    private final CallTranscriptLineRepository transcriptLineRepository;
    private final ConversationService conversationService;
    private final UserRepository userRepository;

    public CallService(
            CallSessionRepository callSessionRepository,
            CallTranscriptLineRepository transcriptLineRepository,
            ConversationService conversationService,
            UserRepository userRepository
    ) {
        this.callSessionRepository = callSessionRepository;
        this.transcriptLineRepository = transcriptLineRepository;
        this.conversationService = conversationService;
        this.userRepository = userRepository;
    }

    @Transactional
    public CallSessionResponse initiate(Long conversationId, Long callerId, Long calleeId, boolean videoCall) {
        conversationService.ensureMember(conversationId, callerId);
        conversationService.ensureMember(conversationId, calleeId);
        if (callerId.equals(calleeId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot call yourself");
        }

        CallSession session = new CallSession();
        session.setConversationId(conversationId);
        session.setCallerId(callerId);
        session.setCalleeId(calleeId);
        session.setStatus(CallStatus.RINGING);
        session.setVideoCall(videoCall);
        callSessionRepository.save(session);
        return CallSessionResponse.from(session);
    }

    @Transactional
    public CallSessionResponse accept(Long callId, Long userId) {
        CallSession session = getCall(callId);
        if (!session.getCalleeId().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only callee can accept");
        }
        if (session.getStatus() != CallStatus.RINGING) {
            throw new ApiException(HttpStatus.CONFLICT, "Call is not ringing");
        }
        session.setStatus(CallStatus.ACTIVE);
        session.setStartedAt(Instant.now());
        return CallSessionResponse.from(session);
    }

    @Transactional
    public CallSessionResponse reject(Long callId, Long userId) {
        CallSession session = getCall(callId);
        if (!session.getCalleeId().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only callee can reject");
        }
        session.setStatus(CallStatus.REJECTED);
        session.setEndedAt(Instant.now());
        return CallSessionResponse.from(session);
    }

    @Transactional
    public CallSessionResponse end(Long callId, Long userId) {
        CallSession session = getCall(callId);
        if (!session.getCallerId().equals(userId) && !session.getCalleeId().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Not a participant");
        }
        if (session.getStatus() == CallStatus.ENDED || session.getStatus() == CallStatus.REJECTED) {
            return CallSessionResponse.from(session);
        }
        session.setEndedAt(Instant.now());
        if (session.getStatus() == CallStatus.RINGING) {
            session.setStatus(CallStatus.MISSED);
        } else {
            session.setStatus(CallStatus.ENDED);
        }
        return CallSessionResponse.from(session);
    }

    @Transactional
    public CallTranscriptLineResponse addTranscriptLine(Long callId, Long userId, AddTranscriptLineRequest request) {
        CallSession session = getCall(callId);
        ensureParticipant(session, userId);
        if (session.getStatus() != CallStatus.RINGING
                && session.getStatus() != CallStatus.ACTIVE
                && session.getStatus() != CallStatus.ENDED) {
            throw new ApiException(HttpStatus.CONFLICT, "Transcript can only be added during or after a call");
        }

        CallTranscriptLine line = new CallTranscriptLine();
        line.setCallSessionId(callId);
        line.setSpeakerId(userId);
        line.setContent(request.content().trim());
        transcriptLineRepository.save(line);

        User speaker = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Speaker not found"));
        return CallTranscriptLineResponse.from(line, speaker.getDisplayName());
    }

    public CallSession getCall(Long callId) {
        return callSessionRepository.findById(callId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Call not found"));
    }

    public void ensureParticipant(CallSession session, Long userId) {
        if (!session.getCallerId().equals(userId) && !session.getCalleeId().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Not a call participant");
        }
    }

    public List<CallHistoryResponse> history(Long conversationId, Long userId) {
        conversationService.ensureMember(conversationId, userId);
        return callSessionRepository.findByConversationIdOrderByCreatedAtDesc(conversationId).stream()
                .map(session -> toHistoryResponse(session, userId))
                .toList();
    }

    public CallDetailResponse getCallDetail(Long conversationId, Long callId, Long userId) {
        conversationService.ensureMember(conversationId, userId);
        CallSession session = getCall(callId);
        if (!session.getConversationId().equals(conversationId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Call not found in this conversation");
        }
        ensureParticipant(session, userId);

        CallHistoryResponse summary = toHistoryResponse(session, userId);
        List<CallTranscriptLineResponse> transcript = transcriptLineRepository
                .findByCallSessionIdOrderBySpokenAtAsc(callId).stream()
                .map(line -> {
                    User speaker = userRepository.findById(line.getSpeakerId())
                            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Speaker not found"));
                    return CallTranscriptLineResponse.from(line, speaker.getDisplayName());
                })
                .toList();
        return new CallDetailResponse(summary, transcript);
    }

    private CallHistoryResponse toHistoryResponse(CallSession session, Long viewerId) {
        Long otherId = session.getCallerId().equals(viewerId) ? session.getCalleeId() : session.getCallerId();
        String otherName = userRepository.findById(otherId)
                .map(User::getDisplayName)
                .orElse("Unknown");
        long lineCount = transcriptLineRepository.countByCallSessionId(session.getId());
        String preview = null;
        CallTranscriptLine lastLine = transcriptLineRepository.findFirstByCallSessionIdOrderBySpokenAtDesc(session.getId());
        if (lastLine != null) {
            preview = truncate(lastLine.getContent(), 80);
        }
        return CallHistoryResponse.from(session, viewerId, otherName, (int) lineCount, preview);
    }

    private String truncate(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        return text.substring(0, max - 3) + "...";
    }
}
