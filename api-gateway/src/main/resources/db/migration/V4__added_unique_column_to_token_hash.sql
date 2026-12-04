DELETE FROM refresh_tokens a
    USING refresh_tokens b
WHERE a.token_hash = b.token_hash
  AND a.id > b.id;

ALTER TABLE refresh_tokens
    ADD CONSTRAINT uq_refresh_tokens_token_hash UNIQUE (token_hash);