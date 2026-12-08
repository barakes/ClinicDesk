-- Payment, per session. price: what this session costs when it differs from the patient's usual price,
-- and what was actually paid, once it's paid (so a later change of price doesn't rewrite the past).
ALTER TABLE appointments ADD COLUMN price INTEGER CHECK (price BETWEEN 0 AND 10000);
ALTER TABLE appointments ADD COLUMN paid_at TIMESTAMPTZ;
ALTER TABLE appointments ADD COLUMN paid_method VARCHAR(10) CHECK (paid_method IN ('bit', 'cash', 'transfer', 'other'));
ALTER TABLE appointments ADD CONSTRAINT appointments_paid_with_method CHECK ((paid_at IS NULL) = (paid_method IS NULL));

CREATE INDEX appointments_unpaid ON appointments (therapist_id, ends_at) WHERE paid_at IS NULL AND status = 'booked';
