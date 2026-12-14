CREATE TABLE IF NOT EXISTS registration_certificate_verification (
    student_id bigint PRIMARY KEY REFERENCES student_profiles(id) ON DELETE CASCADE,
    verified_by varchar(255) NOT NULL,
    verified_at timestamptz NOT NULL DEFAULT now()
);
