ALTER TABLE IF EXISTS student_annual_registration
    ADD COLUMN IF NOT EXISTS registration_fee numeric(14,2),
    ADD COLUMN IF NOT EXISTS tuition_fee numeric(14,2);
^^^
