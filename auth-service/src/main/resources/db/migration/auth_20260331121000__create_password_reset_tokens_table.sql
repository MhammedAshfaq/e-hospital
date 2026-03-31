CREATE TABLE IF NOT EXISTS verification_tokens (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
 principal_type VARCHAR(50) NOT NULL,
 principal_id UUID NOT NULL,
 verification_type VARCHAR(50) NOT NULL,
 channel VARCHAR(50) NOT NULL,
 target_value VARCHAR(255),
 token_hash VARCHAR(128) UNIQUE NOT NULL,
 status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
 attempt_count INTEGER NOT NULL DEFAULT 0,
 expires_at TIMESTAMP NOT NULL,
 used_at TIMESTAMP,
 created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);


CREATE INDEX IF NOT EXISTS idx_verification_tokens_principal ON verification_tokens(principal_type, principal_id);
CREATE INDEX IF NOT EXISTS idx_verification_tokens_token_hash ON verification_tokens(token_hash);
CREATE INDEX IF NOT EXISTS idx_verification_tokens_expires_at ON verification_tokens(expires_at);
CREATE INDEX IF NOT EXISTS idx_verification_tokens_status ON verification_tokens(status);



