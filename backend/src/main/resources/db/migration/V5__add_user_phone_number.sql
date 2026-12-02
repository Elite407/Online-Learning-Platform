-- Add optional unique phone_number column for mobile OTP password recovery
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS phone_number VARCHAR(20) UNIQUE;

CREATE INDEX IF NOT EXISTS idx_users_phone_number ON users(phone_number);
