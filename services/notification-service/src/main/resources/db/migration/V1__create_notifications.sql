CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    recipient_student_id UUID NOT NULL,
    source_event_id UUID NOT NULL UNIQUE,
    type VARCHAR(32) NOT NULL CHECK (type = 'PARCEL_READY'),
    title VARCHAR(160) NOT NULL,
    message VARCHAR(500) NOT NULL,
    parcel_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    read_at TIMESTAMPTZ
);
CREATE INDEX idx_notifications_recipient_created ON notifications (recipient_student_id, created_at DESC);
CREATE INDEX idx_notifications_recipient_unread ON notifications (recipient_student_id, created_at DESC) WHERE read_at IS NULL;
