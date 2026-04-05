CREATE TABLE teams (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    name VARCHAR(200) NOT NULL,
    short_name VARCHAR(10),
    logo_url TEXT,
    colors JSONB DEFAULT '{}',
    delegate_id UUID REFERENCES users(id),
    is_active BOOLEAN DEFAULT true,
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    sync_version BIGINT DEFAULT 1,
    last_modified_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    last_modified_by UUID,
    is_deleted BOOLEAN DEFAULT false
);

CREATE INDEX idx_teams_tenant ON teams(tenant_id);
CREATE INDEX idx_teams_sync ON teams(sync_version);
