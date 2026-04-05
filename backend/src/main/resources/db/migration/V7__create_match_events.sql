CREATE TYPE event_type AS ENUM ('GOAL', 'OWN_GOAL', 'PENALTY_SCORED', 'PENALTY_MISSED', 'YELLOW_CARD', 'RED_CARD', 'SECOND_YELLOW', 'SUBSTITUTION', 'INJURY');

CREATE TABLE match_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id UUID NOT NULL REFERENCES matches(id),
    type event_type NOT NULL,
    player_id UUID REFERENCES players(id),
    team_id UUID NOT NULL REFERENCES teams(id),
    minute INTEGER NOT NULL,
    extra_data JSONB DEFAULT '{}',
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    sync_version BIGINT DEFAULT 1,
    last_modified_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    last_modified_by UUID,
    is_deleted BOOLEAN DEFAULT false
);

CREATE INDEX idx_match_events_match ON match_events(match_id);
CREATE INDEX idx_match_events_player ON match_events(player_id);
CREATE INDEX idx_match_events_sync ON match_events(sync_version);
