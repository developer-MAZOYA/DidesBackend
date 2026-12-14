CREATE TABLE IF NOT EXISTS short_course_enrolment (
    student_id bigint NOT NULL REFERENCES student_profiles(id),
    course_id bigint NOT NULL REFERENCES courses(id),
    academic_year integer NOT NULL,
    enrolled_at timestamptz NOT NULL DEFAULT now(),
    completed_at timestamptz,
    completed_by varchar(255),
    PRIMARY KEY (student_id, course_id, academic_year)
);
