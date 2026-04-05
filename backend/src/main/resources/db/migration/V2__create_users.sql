CREATE TYPE user_role AS ENUM ('SUPER_ADMIN', 'ADMIN', 'REFEREE', 'DELEGATE', 'VIEWER');

CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID REFERENCES tenants(id),
    email VARCHAR(255) UNIQUE NOT NULL,
    password_hash TEXT NOT NULL,
    role user_role NOT NULL DEFAULT 'VIEWER',
    name VARCHAR(200) NOT NULL,
    avatar_url TEXT,
    is_active BOOLEAN DEFAULT true,
    refresh_token TEXT,
    refresh_token_expiry TIMESTAMPTZ,
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    sync_version BIGINT DEFAULT 1,
    last_modified_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    last_modified_by UUID,
    is_deleted BOOLEAN DEFAULT false
);

CREATE INDEX idx_users_tenant ON users(tenant_id);
CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_sync ON users(sync_version);
