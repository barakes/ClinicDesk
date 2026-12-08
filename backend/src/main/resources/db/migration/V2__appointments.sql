-- Lets an exclusion constraint compare a plain column (therapist_id) with "=" next to a time range.
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- A session in the calendar. Cancelled ones are kept (status), so payments and reminders can still see them.
CREATE TABLE appointments (
    id           BIGSERIAL PRIMARY KEY,
    therapist_id BIGINT      NOT NULL REFERENCES therapists (id) ON DELETE CASCADE,
    patient_id   BIGINT      NOT NULL REFERENCES patients (id) ON DELETE CASCADE,
    starts_at    TIMESTAMPTZ NOT NULL,
    ends_at      TIMESTAMPTZ NOT NULL,
    -- The same weekly session: every appointment made together by "every week" shares this.
    series_id    UUID,
    status       VARCHAR(10) NOT NULL DEFAULT 'booked' CHECK (status IN ('booked', 'cancelled')),
    created_at   TIMESTAMPTZ NOT NULL,
    CHECK (ends_at > starts_at),
    -- Two booked sessions of one therapist can never overlap, whatever sends them at the same moment.
    CONSTRAINT appointments_no_overlap EXCLUDE USING gist (
        therapist_id WITH =,
        tstzrange(starts_at, ends_at) WITH &&
    ) WHERE (status = 'booked')
);

CREATE INDEX appointments_therapist_time ON appointments (therapist_id, starts_at);
CREATE INDEX appointments_series ON appointments (series_id);
