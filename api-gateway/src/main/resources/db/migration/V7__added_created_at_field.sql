ALTER TABLE job_executions
    ADD COLUMN created_at TIMESTAMP NOT NULL DEFAULT now();

ALTER TABLE job_executions
    ALTER COLUMN updated_at DROP NOT NULL;
