CREATE TABLE users (
    id           BIGSERIAL PRIMARY KEY,
    telegram_id  BIGINT      NOT NULL UNIQUE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE subjects (
    id           BIGSERIAL PRIMARY KEY,
    type         TEXT   NOT NULL CHECK (type IN ('GROUP', 'TEACHER')),
    external_id  BIGINT NOT NULL,
    name         TEXT   NOT NULL,
    UNIQUE (type, external_id)
);

CREATE TABLE favorites (
    id            BIGSERIAL PRIMARY KEY,
    user_id       BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    subject_id    BIGINT      NOT NULL REFERENCES subjects (id),
    subject_type  TEXT        NOT NULL,
    is_primary    BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, subject_id)
);
CREATE INDEX idx_favorites_subject ON favorites (subject_id);
CREATE UNIQUE INDEX uq_favorites_primary ON favorites (user_id, subject_type) WHERE is_primary;
