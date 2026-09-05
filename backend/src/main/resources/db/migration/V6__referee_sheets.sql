-- =============================================================================
-- V6 — Cédula arbitral.
-- =============================================================================
-- Una cédula nace AUTOMÁTICAMENTE con cada match (status=PENDING).
-- El árbitro asignado al partido carga goles/tarjetas/cambios/lesiones y al
-- final puede CERRAR la cédula (CLOSED) o marcarla DEFAULT (no se jugó).
-- Cuando está CLOSED/DEFAULT, sólo admin (L1/L2/SUPER) puede reabrir o editar
-- (con audit en admin_modified_by/at).
--
-- Extendemos `match_events` con 4 columnas para soportar el detalle completo
-- de la cédula (half, jugador que entra en cambio, motivo, tipo de gol).
-- =============================================================================

ALTER TABLE match_events ADD COLUMN half INT;
ALTER TABLE match_events ADD COLUMN extra_player_id UUID REFERENCES players(id);
ALTER TABLE match_events ADD COLUMN reason TEXT;
ALTER TABLE match_events ADD COLUMN goal_type VARCHAR(20);

ALTER TABLE match_events ADD CONSTRAINT chk_match_events_half
    CHECK (half IS NULL OR half BETWEEN 1 AND 4);
ALTER TABLE match_events ADD CONSTRAINT chk_match_events_goal_type
    CHECK (goal_type IS NULL OR goal_type IN ('NORMAL','PENALTY','OWN_GOAL'));

-- match_referee_sheets — una por match (1:1).
CREATE TABLE match_referee_sheets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id UUID NOT NULL UNIQUE REFERENCES matches(id),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    default_reason TEXT,
    summary_notes TEXT,
    pdf_url TEXT,

    -- Firmas (D-2 — por ahora nullable, sin uso)
    signature_referee TEXT,
    signature_home_captain TEXT,
    signature_away_captain TEXT,
    captain_home_player_id UUID REFERENCES players(id),
    captain_away_player_id UUID REFERENCES players(id),

    -- Audit del cierre y posibles modificaciones admin
    closed_by UUID REFERENCES users(id),
    closed_at TIMESTAMPTZ,
    admin_modified_by UUID REFERENCES users(id),
    admin_modified_at TIMESTAMPTZ,

    -- Audit estándar
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by UUID REFERENCES users(id),
    last_modified_by UUID REFERENCES users(id),
    last_modified_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    sync_version BIGINT NOT NULL DEFAULT 1,

    CONSTRAINT chk_referee_sheet_status CHECK (status IN ('PENDING','IN_REVIEW','CLOSED','DEFAULT'))
);

CREATE INDEX idx_referee_sheets_match ON match_referee_sheets(match_id);

-- Backfill: crear sheet PENDING para todos los matches existentes.
INSERT INTO match_referee_sheets (match_id, status)
SELECT id, 'PENDING' FROM matches WHERE is_deleted = false
ON CONFLICT DO NOTHING;
