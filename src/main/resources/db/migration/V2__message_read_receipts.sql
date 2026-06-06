ALTER TABLE messages
    ADD COLUMN delivered_at TIMESTAMP NULL AFTER sent_at,
    ADD COLUMN read_at TIMESTAMP NULL AFTER delivered_at;

ALTER TABLE conversation_members
    ADD COLUMN last_read_at TIMESTAMP NULL;
