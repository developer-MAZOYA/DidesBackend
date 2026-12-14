ALTER TABLE annual_registration_charge
    ADD COLUMN IF NOT EXISTS voided_at timestamptz,
    ADD COLUMN IF NOT EXISTS voided_by varchar(255),
    ADD COLUMN IF NOT EXISTS void_reason varchar(180);
