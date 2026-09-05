-- =============================================================================
-- V5 — Cuerpo técnico (team_staff) + alineaciones de partido (match_lineups).
-- =============================================================================
--
-- team_staff: una persona por fila. Pueden haber múltiples filas con el mismo
--   role en un mismo equipo (varios médicos, varios utileros, etc.).
--
-- match_lineups: una alineación por (match, team). El DT (o el árbitro si el
--   DT no llenó) la carga antes del partido. Estado DRAFT vs CONFIRMED.
--   Audit completo via submitted_by + last_modified_by.
--
-- match_lineup_players: titulares + suplentes de la alineación.
-- match_lineup_staff:   cuerpo técnico convocado al partido.
-- =============================================================================

-- Cuerpo técnico del equipo. Una persona por fila (Juan Pérez - Médico).
-- Pueden haber MÚLTIPLES filas con el mismo role (varios médicos, etc.).
CREATE TABLE team_staff (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_l1_id UUID NOT NULL REFERENCES users(id),
    team_id UUID NOT NULL REFERENCES teams(id),
    name VARCHAR(200) NOT NULL,
    role VARCHAR(30) NOT NULL,
    photo_url TEXT,
    is_active BOOLEAN NOT NULL DEFAULT true,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by UUID REFERENCES users(id),
    last_modified_by UUID REFERENCES users(id),
    last_modified_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    sync_version BIGINT NOT NULL DEFAULT 1,
    is_deleted BOOLEAN NOT NULL DEFAULT false,

    CONSTRAINT chk_team_staff_role CHECK (role IN (
        'DIRECTOR_TECNICO','AUXILIAR_TECNICO','PREPARADOR_FISICO',
        'ENTRENADOR_PORTEROS','MEDICO','FISIOTERAPEUTA','DELEGADO','UTILERO'
    ))
);
CREATE INDEX idx_team_staff_owner_l1 ON team_staff(owner_l1_id);
CREATE INDEX idx_team_staff_team ON team_staff(team_id);

-- Alineación por (match, team). Una sola por equipo por partido.
CREATE TABLE match_lineups (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id UUID NOT NULL REFERENCES matches(id),
    team_id UUID NOT NULL REFERENCES teams(id),
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    captain_player_id UUID REFERENCES players(id),
    goalkeeper_player_id UUID REFERENCES players(id),  -- portero titular designado

    submitted_by UUID REFERENCES users(id),
    submitted_at TIMESTAMPTZ,
    -- Audit completo: cada cambio identifica quién (DT, árbitro, admin)
    created_by UUID REFERENCES users(id),
    last_modified_by UUID REFERENCES users(id),
    last_modified_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    sync_version BIGINT NOT NULL DEFAULT 1,

    CONSTRAINT chk_match_lineup_status CHECK (status IN ('DRAFT','CONFIRMED')),
    UNIQUE (match_id, team_id)
);
CREATE INDEX idx_match_lineups_match ON match_lineups(match_id);

-- Jugadores en la alineación: titulares y suplentes.
CREATE TABLE match_lineup_players (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_lineup_id UUID NOT NULL REFERENCES match_lineups(id) ON DELETE CASCADE,
    player_id UUID NOT NULL REFERENCES players(id),
    role VARCHAR(20) NOT NULL,  -- 'STARTER' | 'SUBSTITUTE'
    is_backup_goalkeeper BOOLEAN NOT NULL DEFAULT false,  -- sólo para SUBSTITUTE

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by UUID REFERENCES users(id),

    CONSTRAINT chk_lineup_player_role CHECK (role IN ('STARTER','SUBSTITUTE')),
    UNIQUE (match_lineup_id, player_id)
);
CREATE INDEX idx_lineup_players_lineup ON match_lineup_players(match_lineup_id);

-- Cuerpo técnico en la alineación.
CREATE TABLE match_lineup_staff (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_lineup_id UUID NOT NULL REFERENCES match_lineups(id) ON DELETE CASCADE,
    team_staff_id UUID NOT NULL REFERENCES team_staff(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by UUID REFERENCES users(id),

    UNIQUE (match_lineup_id, team_staff_id)
);
CREATE INDEX idx_lineup_staff_lineup ON match_lineup_staff(match_lineup_id);
