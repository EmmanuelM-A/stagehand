ALTER TABLE workflow_steps
    DROP CONSTRAINT IF EXISTS workflow_steps_workflow_id_fkey;

ALTER TABLE workflow_steps
    ADD CONSTRAINT workflow_steps_workflow_id_fkey
        FOREIGN KEY (workflow_id)
            REFERENCES workflows (id)
            ON DELETE CASCADE;
