CREATE TYPE match_status AS ENUM ('SCHEDULED', 'LIVE', 'FINISHED', 'POSTPONED', 'CANCELLED');

CREATE TABLE venues (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    name VARCHAR(200) NOT NULL,
    address TEXT,
    capacity INTEGER,
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    sync_version BIGINT DEFAULT 1,
    last_modified_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    last_modified_by UUID,
    is_deleted BOOLEAN DEFAULT false
);

CREATE TABLE referees (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    user_id UUID REFERENCES users(id),
    name VARCHAR(200) NOT NULL,
    license_number VARCHAR(50),
    photo_url TEXT,
    is_active BOOLEAN DEFAULT true,
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    sync_version BIGINT DEFAULT 1,
    last_modified_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    last_modified_by UUID,
    is_deleted BOOLEAN DEFAULT false
);

CREATE TABLE matches (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    tournament_id UUID NOT NULL REFERENCES tournaments(id),
    home_team_id UUID NOT NULL REFERENCES teams(id),
    away_team_id UUID NOT NULL REFERENCES teams(id),
    referee_id UUID REFERENCES referees(id),
    venue_id UUID REFERENCES venues(id),
    match_date TIMESTAMPTZ NOT NULL,
    home_score INTEGER DEFAULT 0,
    away_score INTEGER DEFAULT 0,
    status match_status NOT NULL DEFAULT 'SCHEDULED',
    matchday INTEGER,
    notes TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    sync_version BIGINT DEFAULT 1,
    last_modified_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    last_modified_by UUID,
    is_deleted BOOLEAN DEFAULT false
);

CREATE INDEX idx_matches_tenant ON matches(tenant_id);
CREATE INDEX idx_matches_tournament ON matches(tournament_id);
CREATE INDEX idx_matches_date ON matches(match_date);
CREATE INDEX idx_matches_sync ON matches(sync_version);
CREATE INDEX idx_venues_tenant ON venues(tenant_id);
CREATE INDEX idx_referees_tenant ON referees(tenant_id);
