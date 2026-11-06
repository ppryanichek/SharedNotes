CREATE TABLE note_shares
(
    note_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    role VARCHAR(50) NOT NULL,
    CONSTRAINT pk_note_shares
        PRIMARY KEY (note_id, user_id),
    CONSTRAINT fk_note_shares_user
        FOREIGN KEY (user_id) REFERENCES users (id)
            ON DELETE CASCADE,
    CONSTRAINT fk_note_shares_note
        FOREIGN KEY (note_id) REFERENCES notes (id)
            ON DELETE CASCADE
);

CREATE INDEX idx_note_shares_user_id ON note_shares (user_id);