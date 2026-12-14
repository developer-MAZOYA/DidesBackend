CREATE TABLE IF NOT EXISTS admission_documents (
    admission_id bigint NOT NULL REFERENCES admissions(id) ON DELETE CASCADE,
    document_type varchar(255) NOT NULL,
    content bytea NOT NULL,
    PRIMARY KEY (admission_id, document_type)
);
