BEGIN;
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role IN
    ('ADMIN','DIRECTOR','ADMISSIONUSER','STAFF','STUDENT','ACADEMIC','FINANCE','LECTURER','WARDEN'));

CREATE TABLE IF NOT EXISTS lecturer_subject (
    lecturer_id bigint NOT NULL REFERENCES users(id),
    subject_id bigint NOT NULL REFERENCES subjects(id) ON DELETE CASCADE,
    academic_year integer NOT NULL,
    PRIMARY KEY (lecturer_id, subject_id, academic_year)
);
CREATE TABLE IF NOT EXISTS semester_score_entry (
    academic_year integer NOT NULL,
    semester integer NOT NULL CHECK (semester IN (1, 2)),
    open boolean NOT NULL,
    changed_by varchar(255) NOT NULL,
    changed_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (academic_year, semester)
);
CREATE TABLE IF NOT EXISTS accommodation_assignment (
    student_id bigint NOT NULL REFERENCES student_profiles(id),
    academic_year integer NOT NULL,
    room varchar(80) NOT NULL,
    bed varchar(40) NOT NULL,
    assigned_by varchar(255) NOT NULL,
    PRIMARY KEY (student_id, academic_year),
    UNIQUE (academic_year, room, bed)
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_courses_department_id ON courses(id);

CREATE TABLE IF NOT EXISTS programme_timetable (
    course_id bigint NOT NULL REFERENCES courses(id),
    academic_year integer NOT NULL,
    year_of_study integer NOT NULL CHECK (year_of_study > 0),
    semester integer NOT NULL CHECK (semester IN (1, 2)),
    kind varchar(12) NOT NULL CHECK (kind IN ('TEACHING','EXAM')),
    document bytea NOT NULL,
    published_by varchar(255) NOT NULL,
    published_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (course_id, academic_year, year_of_study, semester, kind)
);
COMMIT;
