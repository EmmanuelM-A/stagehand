ALTER TABLE file_metadata
    ADD CONSTRAINT uq_file_metadata_storage_key UNIQUE (storage_key);

ALTER TABLE workflow_executions
    ADD COLUMN input_file_id UUID REFERENCES file_metadata(id),
    ADD COLUMN report_file_id UUID REFERENCES file_metadata(id);