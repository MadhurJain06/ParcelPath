CREATE SEQUENCE parcel_tracking_number_seq START WITH 1;

CREATE TABLE parcels (
    id UUID PRIMARY KEY,
    tracking_code VARCHAR(32) NOT NULL UNIQUE,
    student_id UUID NOT NULL,
    carrier TEXT,
    carrier_reference TEXT,
    description TEXT,
    status VARCHAR(32) NOT NULL,
    received_at TIMESTAMPTZ NOT NULL,
    ready_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_parcels_status CHECK (status IN ('RECEIVED', 'AWAITING_PICKUP', 'COLLECTED'))
);

CREATE INDEX idx_parcels_student_received ON parcels (student_id, received_at DESC);
CREATE INDEX idx_parcels_status ON parcels (status);

CREATE TABLE parcel_status_history (
    id UUID PRIMARY KEY,
    parcel_id UUID NOT NULL REFERENCES parcels(id),
    from_status VARCHAR(32),
    to_status VARCHAR(32) NOT NULL,
    changed_by UUID NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL,
    source VARCHAR(16) NOT NULL,
    reason TEXT,
    CONSTRAINT ck_parcel_history_from_status CHECK (
        from_status IS NULL OR from_status IN ('RECEIVED', 'AWAITING_PICKUP', 'COLLECTED')
    ),
    CONSTRAINT ck_parcel_history_to_status CHECK (
        to_status IN ('RECEIVED', 'AWAITING_PICKUP', 'COLLECTED')
    ),
    CONSTRAINT ck_parcel_history_source CHECK (source IN ('INTAKE', 'READY', 'PICKUP'))
);

CREATE INDEX idx_parcel_history_parcel_changed ON parcel_status_history (parcel_id, changed_at, id);

CREATE TABLE notification_outbox (
    id UUID PRIMARY KEY,
    event_type VARCHAR(32) NOT NULL,
    aggregate_id UUID NOT NULL REFERENCES parcels(id),
    payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ,
    delivered_at TIMESTAMPTZ,
    last_error VARCHAR(1000),
    CONSTRAINT ck_notification_outbox_event_type CHECK (event_type = 'PARCEL_READY')
);

CREATE INDEX idx_notification_outbox_pending ON notification_outbox (next_attempt_at, created_at)
    WHERE delivered_at IS NULL;

CREATE TABLE request_idempotency (
    id UUID PRIMARY KEY,
    operation_scope VARCHAR(64) NOT NULL,
    actor_id UUID NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    response_status INTEGER,
    response_body JSONB,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_request_idempotency_scope_actor_key UNIQUE (operation_scope, actor_id, idempotency_key),
    CONSTRAINT ck_request_idempotency_response CHECK (
        (response_status IS NULL AND response_body IS NULL)
        OR (response_status IS NOT NULL AND response_body IS NOT NULL)
    )
);

CREATE INDEX idx_request_idempotency_expiry ON request_idempotency (expires_at);
