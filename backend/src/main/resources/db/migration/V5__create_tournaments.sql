CREATE TYPE tournament_format AS ENUM ('LEAGUE', 'KNOCKOUT', 'GROUP_STAGE');
CREATE TYPE tournament_status AS ENUM ('DRAFT', 'ACTIVE', 'FINISHED', 'CANCELLED');

CREATE TABLE seasons (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    name VARCHAR(200) NOT NULL,
    start_date DATE,
    end_date DATE,
    is_active BOOLEAN DEFAULT true,
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    sync_version BIGINT DEFAULT 1,
    last_modified_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    last_modified_by UUID,
    is_deleted BOOLEAN DEFAULT false
);

CREATE TABLE tournaments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    season_id UUID REFERENCES seasons(id),
    name VARCHAR(200) NOT NULL,
    format tournament_format NOT NULL DEFAULT 'LEAGUE',
    status tournament_status NOT NULL DEFAULT 'DRAFT',
    start_date DATE,
    end_date DATE,
    rules JSONB DEFAULT '{"points_win": 3, "points_draw": 1, "points_loss": 0}',
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    sync_version BIGINT DEFAULT 1,
    last_modified_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    last_modified_by UUID,
    is_deleted BOOLEAN DEFAULT false
);

CREATE TABLE tournament_teams (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tournament_id UUID NOT NULL REFERENCES tournaments(id),
    team_id UUID NOT NULL REFERENCES teams(id),
    group_name VARCHAR(50),
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    UNIQUE(tournament_id, team_id)
);

CREATE INDEX idx_tournaments_tenant ON tournaments(tenant_id);
CREATE INDEX idx_tournaments_sync ON tournaments(sync_version);
CREATE INDEX idx_seasons_tenant ON seasons(tenant_id);
