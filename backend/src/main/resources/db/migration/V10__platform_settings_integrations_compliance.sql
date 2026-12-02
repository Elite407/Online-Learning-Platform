-- ADM-032 (FR-A29), ADM-034 (FR-A30), ADM-048 (FR-A32):
-- Platform settings, privacy/data-retention compliance, and third-party integration configs
CREATE TABLE IF NOT EXISTS platform_settings (
    id            SERIAL PRIMARY KEY,
    setting_key   VARCHAR(100) NOT NULL UNIQUE,
    setting_value TEXT         NOT NULL,
    category      VARCHAR(50)  NOT NULL DEFAULT 'GENERAL',
    description   VARCHAR(255),
    updated_by    INTEGER      REFERENCES users(id) ON DELETE SET NULL,
    updated_at    TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS integration_configs (
    id                SERIAL PRIMARY KEY,
    integration_type  VARCHAR(50)  NOT NULL UNIQUE,
    provider_name     VARCHAR(100) NOT NULL,
    enabled           BOOLEAN      NOT NULL DEFAULT TRUE,
    endpoint_url      VARCHAR(500),
    config_json       TEXT,
    masked_api_key    VARCHAR(100),
    status            VARCHAR(30)  NOT NULL DEFAULT 'CONFIGURED',
    last_checked_at   TIMESTAMP,
    updated_by        INTEGER      REFERENCES users(id) ON DELETE SET NULL,
    updated_at        TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_platform_settings_category ON platform_settings(category);
CREATE INDEX IF NOT EXISTS idx_integration_configs_type ON integration_configs(integration_type);
