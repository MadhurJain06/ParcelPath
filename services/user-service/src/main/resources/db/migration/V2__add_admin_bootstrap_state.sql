CREATE TABLE admin_bootstrap_state (
    id SMALLINT PRIMARY KEY,
    completed_at TIMESTAMPTZ,
    admin_user_id UUID REFERENCES users(id),
    CONSTRAINT ck_admin_bootstrap_singleton CHECK (id = 1),
    CONSTRAINT ck_admin_bootstrap_completion CHECK (
        (completed_at IS NULL AND admin_user_id IS NULL)
        OR (completed_at IS NOT NULL AND admin_user_id IS NOT NULL)
    )
);

INSERT INTO admin_bootstrap_state (id, completed_at, admin_user_id) VALUES (1, NULL, NULL);
