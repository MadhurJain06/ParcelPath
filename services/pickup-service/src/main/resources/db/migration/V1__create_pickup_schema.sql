CREATE TABLE pickup_otps (
    id UUID PRIMARY KEY,
    parcel_id UUID NOT NULL,
    student_id UUID NOT NULL,
    otp_digest BYTEA NOT NULL,
    response_ciphertext BYTEA,
    idempotency_key VARCHAR(128) NOT NULL,
    request_fingerprint VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    failed_attempts INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(16) NOT NULL,
    redeemed_at TIMESTAMPTZ,
    redeemed_by UUID,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_pickup_issue_key UNIQUE(student_id, idempotency_key),
    CONSTRAINT ck_pickup_otp_attempts CHECK (failed_attempts BETWEEN 0 AND 5),
    CONSTRAINT ck_pickup_otp_status CHECK (status IN ('ACTIVE','REDEEMED','EXPIRED','LOCKED','REPLACED'))
);
CREATE UNIQUE INDEX uq_pickup_active_parcel ON pickup_otps(parcel_id) WHERE status = 'ACTIVE';
CREATE INDEX idx_pickup_otp_owner ON pickup_otps(parcel_id, student_id, status);
CREATE INDEX idx_pickup_otp_expiry ON pickup_otps(expires_at);

CREATE TABLE verification_operations (
    id UUID PRIMARY KEY,
    operation_scope VARCHAR(64) NOT NULL,
    requested_by UUID NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_fingerprint VARCHAR(64) NOT NULL,
    otp_id UUID,
    parcel_id UUID NOT NULL,
    outcome VARCHAR(16) NOT NULL,
    result_code VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_verification_operation UNIQUE(operation_scope, requested_by, idempotency_key),
    CONSTRAINT ck_verification_outcome CHECK(outcome IN ('SUCCESS','FAILURE'))
);
CREATE INDEX idx_verification_operations_parcel ON verification_operations(parcel_id, created_at);
