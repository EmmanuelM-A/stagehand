ALTER TABLE job_executions
    ADD COLUMN started_at TIMESTAMP;

ALTER TABLE job_executions
    ADD COLUMN finished_at TIMESTAMP;
