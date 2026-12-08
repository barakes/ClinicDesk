-- The patient's answer through the link in the reminder: coming, or can't come. Empty until they answer.
ALTER TABLE appointments ADD COLUMN response VARCHAR(10) CHECK (response IN ('coming', 'cancel'));
ALTER TABLE appointments ADD COLUMN responded_at TIMESTAMPTZ;
