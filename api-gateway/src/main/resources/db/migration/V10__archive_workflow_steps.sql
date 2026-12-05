ALTER TABLE workflow_steps ADD COLUMN archived_at TIMESTAMPTZ;
ALTER TABLE workflows ADD COLUMN steps_archived_at TIMESTAMPTZ;
CREATE INDEX idx_workflow_steps_active ON workflow_steps (workflow_id) WHERE archived_at IS NULL;