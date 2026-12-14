BEGIN;
ALTER TABLE student_profiles ALTER COLUMN registration_number DROP NOT NULL;
CREATE TABLE IF NOT EXISTS student_annual_registration (
    student_id bigint NOT NULL REFERENCES student_profiles(id),
    academic_year integer NOT NULL,
    amount_due numeric(14,2) NOT NULL CHECK (amount_due >= 0),
    amount_paid numeric(14,2) NOT NULL CHECK (amount_paid >= 0),
    finance_reference varchar(120) NOT NULL,
    reviewed_by varchar(255) NOT NULL,
    reviewed_at timestamptz NOT NULL DEFAULT now(),
    completed_at timestamptz,
    PRIMARY KEY (student_id, academic_year)
);
COMMIT;
