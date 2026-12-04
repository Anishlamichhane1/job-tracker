-- V1: initial JobTrail schema.
-- Flyway runs this once and records it in flyway_schema_history.
-- Never edit this file after it has run; add V2__something.sql instead.

CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE job_applications (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    company      VARCHAR(200)  NOT NULL,
    title        VARCHAR(200)  NOT NULL,
    location     VARCHAR(200),
    url          VARCHAR(2048),
    source       VARCHAR(20)   NOT NULL DEFAULT 'OTHER',
    status       VARCHAR(20)   NOT NULL DEFAULT 'SAVED',
    salary       VARCHAR(100),
    notes        TEXT,
    applied_on   DATE,
    follow_up_on DATE,
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    -- The same user can't save the same posting twice.
    -- (Postgres treats NULLs as distinct, so rows without a URL are fine.)
    CONSTRAINT uq_application_user_url UNIQUE (user_id, url)
);

CREATE INDEX idx_application_user_status ON job_applications (user_id, status);
CREATE INDEX idx_application_user_follow_up ON job_applications (user_id, follow_up_on);

CREATE TABLE status_changes (
    id             BIGSERIAL PRIMARY KEY,
    application_id BIGINT      NOT NULL REFERENCES job_applications (id) ON DELETE CASCADE,
    from_status    VARCHAR(20),
    to_status      VARCHAR(20) NOT NULL,
    changed_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_status_change_application ON status_changes (application_id, changed_at);
