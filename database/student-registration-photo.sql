CREATE TABLE IF NOT EXISTS student_registration_photo (
    student_id bigint NOT NULL REFERENCES student_profiles(id) ON DELETE CASCADE,
    academic_year integer NOT NULL,
    photo bytea NOT NULL,
    uploaded_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (student_id, academic_year)
);
