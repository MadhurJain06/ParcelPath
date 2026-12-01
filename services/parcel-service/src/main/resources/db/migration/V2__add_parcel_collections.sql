CREATE TABLE collections (
    id UUID PRIMARY KEY,
    parcel_id UUID NOT NULL UNIQUE REFERENCES parcels(id),
    student_id UUID NOT NULL,
    verified_by UUID NOT NULL,
    collected_at TIMESTAMPTZ NOT NULL,
    pickup_operation_id UUID NOT NULL UNIQUE
);
