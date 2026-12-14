-- Acceptance is recorded on the application during submission.
-- Old databases still require a value in the sponsorship table at draft save time.
ALTER TABLE IF EXISTS public.sponsorship
    ALTER COLUMN agree_terms_of_dides SET DEFAULT false;
