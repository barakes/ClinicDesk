-- When the therapist sent this session's reminder (from the reminders list); empty until then.
ALTER TABLE appointments ADD COLUMN reminded_at TIMESTAMPTZ;

-- The therapist's own wording for reminders; empty means the default one.
ALTER TABLE therapists ADD COLUMN reminder_text VARCHAR(500);
