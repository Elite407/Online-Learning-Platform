-- Idempotent safety migration ensuring AI Token Usage & BYOK tables exist
-- even on environments where version 13 was previously occupied in flyway_schema_history.

CREATE TABLE IF NOT EXISTS ai_token_usage (
    id                BIGSERIAL PRIMARY KEY,
    user_id           INTEGER      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    feature           VARCHAR(50)  NOT NULL,
    provider          VARCHAR(50)  NOT NULL,
    prompt_tokens     INTEGER      NOT NULL DEFAULT 0,
    completion_tokens INTEGER      NOT NULL DEFAULT 0,
    used_byok         BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at        TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS ai_user_api_keys (
    id                SERIAL PRIMARY KEY,
    user_id           INTEGER      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    provider          VARCHAR(50)  NOT NULL,
    encrypted_api_key TEXT         NOT NULL,
    key_last_four     VARCHAR(8)   NOT NULL,
    updated_at        TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ai_user_api_key UNIQUE (user_id, provider)
);

CREATE TABLE IF NOT EXISTS ai_user_quota_overrides (
    user_id          INTEGER   PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    daily_token_limit BIGINT   NOT NULL,
    updated_by       INTEGER   REFERENCES users(id) ON DELETE SET NULL,
    updated_at       TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ai_token_usage_user_created ON ai_token_usage(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_ai_user_api_keys_user ON ai_user_api_keys(user_id);
