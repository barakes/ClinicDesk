-- A therapist's account: an email and a password hash.
CREATE TABLE therapists (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL
);

-- A sign-in: only the SHA-256 of the token the browser holds.
CREATE TABLE auth_tokens (
    token_hash   VARCHAR(64) PRIMARY KEY,
    therapist_id BIGINT      NOT NULL REFERENCES therapists (id) ON DELETE CASCADE,
    expires_at   TIMESTAMPTZ NOT NULL
);

CREATE INDEX auth_tokens_expires_at ON auth_tokens (expires_at);

-- A patient: who and how to reach them. Nothing about the therapy itself.
CREATE TABLE patients (
    id            BIGSERIAL PRIMARY KEY,
    therapist_id  BIGINT      NOT NULL REFERENCES therapists (id) ON DELETE CASCADE,
    name          VARCHAR(60) NOT NULL,
    phone         VARCHAR(15) NOT NULL,
    session_price INTEGER CHECK (session_price BETWEEN 0 AND 10000),
    created_at    TIMESTAMPTZ NOT NULL
);

CREATE INDEX patients_therapist ON patients (therapist_id, name);
