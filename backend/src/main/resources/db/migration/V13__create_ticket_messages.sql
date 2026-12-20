CREATE TABLE ticket_messages (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ticket_id   bigint NOT NULL REFERENCES tickets (id) ON DELETE CASCADE,
    sender_id   bigint NOT NULL REFERENCES users (id),
    body        varchar(5000) NOT NULL,
    created_at  timestamptz NOT NULL,
    updated_at  timestamptz NOT NULL,
    CONSTRAINT ticket_messages_body_check CHECK (body = btrim(body) AND body <> '')
);

CREATE INDEX ticket_messages_ticket_created_idx ON ticket_messages (ticket_id, created_at, id);
