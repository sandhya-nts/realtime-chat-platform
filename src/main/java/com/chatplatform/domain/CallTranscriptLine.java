package com.chatplatform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "call_transcript_lines")
@Getter
@Setter
public class CallTranscriptLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "call_session_id", nullable = false)
    private Long callSessionId;

    @Column(name = "speaker_id", nullable = false)
    private Long speakerId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "spoken_at", nullable = false, updatable = false)
    private Instant spokenAt = Instant.now();
}
