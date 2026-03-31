CREATE TABLE IF NOT EXISTS sessions (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
 admin_id UUID NOT NULL,
 scope VARCHAR(50) NOT NULL,
 refresh_token_hash VARCHAR(128) UNIQUE NOT NULL,
 device_id VARCHAR(255),
 device_name VARCHAR(255),
 ip_address VARCHAR(45),
 user_agent VARCHAR(1024),
 fcm_token VARCHAR(2048),
 expires_at TIMESTAMP NOT NULL,
 revoked_at TIMESTAMP,
 active BOOLEAN DEFAULT TRUE,
 created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,


 CONSTRAINT fk_sessions_admin
   FOREIGN KEY (admin_id) REFERENCES admins(id) ON DELETE CASCADE
);


CREATE INDEX IF NOT EXISTS idx_sessions_admin_id ON sessions(admin_id);
CREATE INDEX IF NOT EXISTS idx_sessions_refresh_token_hash ON sessions(refresh_token_hash);
CREATE INDEX IF NOT EXISTS idx_sessions_active ON sessions(active);
CREATE INDEX IF NOT EXISTS idx_sessions_expires_at ON sessions(expires_at);



