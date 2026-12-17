CREATE TABLE app_user (
    id            BIGSERIAL PRIMARY KEY,
    username      VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(20) NOT NULL
);

CREATE TABLE claim (
    id                UUID PRIMARY KEY,
    claimant          VARCHAR(50) NOT NULL,
    policy_number     VARCHAR(50) NOT NULL,
    policy_start_date DATE,
    claimed_amount    NUMERIC(14,2) NOT NULL,
    description       TEXT NOT NULL,
    status            VARCHAR(30) NOT NULL,
    context           TEXT NOT NULL,
    decision          VARCHAR(20),
    explanation       TEXT,
    payable_amount    NUMERIC(14,2),
    created_at        TIMESTAMP NOT NULL,
    updated_at        TIMESTAMP NOT NULL,
    version           BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX ix_claim_claimant ON claim (claimant);

CREATE TABLE audit_entry (
    id       BIGSERIAL PRIMARY KEY,
    claim_id UUID NOT NULL REFERENCES claim(id),
    at       TIMESTAMP NOT NULL,
    actor    VARCHAR(50) NOT NULL,
    action   VARCHAR(50) NOT NULL,
    detail   TEXT
);
CREATE INDEX ix_audit_claim ON audit_entry (claim_id, id);

-- Idempotency: a reply is applied at most once, even if Kafka redelivers it.
CREATE TABLE processed_message (
    message_id   VARCHAR(200) PRIMARY KEY,
    processed_at TIMESTAMP NOT NULL
);
