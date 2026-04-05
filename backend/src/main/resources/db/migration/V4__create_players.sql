CREATE TYPE player_position AS ENUM ('GK', 'DEF', 'MID', 'FWD');

CREATE TABLE players (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    team_id UUID NOT NULL REFERENCES teams(id),
    name VARCHAR(200) NOT NULL,
    jersey_number INTEGER,
    position player_position NOT NULL,
    birth_date DATE,
    photo_url TEXT,
    curp VARCHAR(18) UNIQUE,
    is_active BOOLEAN DEFAULT true,
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    sync_version BIGINT DEFAULT 1,
    last_modified_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    last_modified_by UUID,
    is_deleted BOOLEAN DEFAULT false
);

CREATE INDEX idx_players_tenant ON players(tenant_id);
CREATE INDEX idx_players_team ON players(team_id);
CREATE INDEX idx_players_sync ON players(sync_version);
