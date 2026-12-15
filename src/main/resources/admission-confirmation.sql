ALTER TABLE IF EXISTS admissions
    ADD COLUMN IF NOT EXISTS confirmation_failures integer NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS confirmation_retry_at timestamp;
^^^
-- Six-digit codes are verified against one locked admission, so different offers
-- may safely receive the same code. Remove the old global uniqueness constraint.
DO $migration$
DECLARE
    constraint_name text;
BEGIN
    FOR constraint_name IN
        SELECT constraint_row.conname
        FROM pg_constraint constraint_row
        JOIN pg_attribute code_column ON code_column.attrelid = constraint_row.conrelid
            AND code_column.attname = 'confirmation_code'
        WHERE constraint_row.conrelid = to_regclass('admissions')
            AND constraint_row.contype = 'u'
            AND constraint_row.conkey = ARRAY[code_column.attnum]
    LOOP
        EXECUTE format('ALTER TABLE admissions DROP CONSTRAINT %I', constraint_name);
    END LOOP;
END;
$migration$;
^^^
