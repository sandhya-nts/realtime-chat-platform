ALTER TABLE call_sessions
    ADD COLUMN video_call BOOLEAN NOT NULL DEFAULT FALSE AFTER status;

CREATE TABLE call_transcript_lines (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    call_session_id BIGINT NOT NULL,
    speaker_id BIGINT NOT NULL,
    content TEXT NOT NULL,
    spoken_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ctl_call FOREIGN KEY (call_session_id) REFERENCES call_sessions (id),
    CONSTRAINT fk_ctl_speaker FOREIGN KEY (speaker_id) REFERENCES users (id),
    INDEX idx_ctl_call_spoken (call_session_id, spoken_at)
);
