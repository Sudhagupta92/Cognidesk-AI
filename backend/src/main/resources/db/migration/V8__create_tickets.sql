-- Support tickets raised by customers and managed by agents and admins.

CREATE SEQUENCE ticket_number_seq START WITH 1001 INCREMENT BY 1;

CREATE TABLE tickets (
    id                    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ticket_number         varchar(20)   NOT NULL,
    subject               varchar(200)  NOT NULL,
    description           varchar(5000) NOT NULL,
    category_id           bigint        NOT NULL REFERENCES categories (id),
    priority              varchar(10)   NOT NULL,
    status                varchar(30)   NOT NULL,
    customer_id           bigint        NOT NULL REFERENCES users (id),
    assigned_agent_id     bigint        REFERENCES users (id) ON DELETE SET NULL,
    first_response_due_at timestamptz   NOT NULL,
    resolution_due_at     timestamptz   NOT NULL,
    first_responded_at    timestamptz,
    resolved_at           timestamptz,
    closed_at             timestamptz,
    created_at            timestamptz   NOT NULL,
    updated_at            timestamptz   NOT NULL,

    CONSTRAINT tickets_ticket_number_key UNIQUE (ticket_number),
    CONSTRAINT tickets_ticket_number_check CHECK (ticket_number ~ '^HD-[0-9]+$'),
    CONSTRAINT tickets_subject_check CHECK (subject = btrim(subject) AND subject <> ''),
    CONSTRAINT tickets_description_check CHECK (description = btrim(description) AND description <> ''),
    CONSTRAINT tickets_priority_check CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')),
    CONSTRAINT tickets_status_check
        CHECK (status IN ('OPEN', 'IN_PROGRESS', 'WAITING_FOR_CUSTOMER', 'RESOLVED', 'CLOSED'))
);

CREATE INDEX tickets_customer_id_idx ON tickets (customer_id);
CREATE INDEX tickets_assigned_agent_id_idx ON tickets (assigned_agent_id);
CREATE INDEX tickets_category_id_idx ON tickets (category_id);
CREATE INDEX tickets_status_priority_idx ON tickets (status, priority);
CREATE INDEX tickets_created_at_idx ON tickets (created_at DESC);
