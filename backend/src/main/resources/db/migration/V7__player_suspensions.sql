-- =============================================================================
-- V7 — Suspensiones de jugadores (cédula arbitral, Fase D-3).
-- =============================================================================
-- Una "suspensión" es creada manualmente por un L1/L2 admin (NO se genera
-- automáticamente desde tarjetas).
--
-- Modos:
--  - Por fecha: ends_at fija la fecha de fin; la suspensión se desactiva sola
--    cuando hoy > ends_at (lazy en list()).
--  - Por partidos: matches_count fija N partidos del equipo del jugador. Cada
--    vez que una cédula CLOSED (no DEFAULT) de un partido del equipo se cierra,
--    decrementa matches_remaining (pivot evita doble conteo).
-- =============================================================================

CREATE TABLE player_suspensions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_l1_id UUID NOT NULL REFERENCES users(id),
    player_id UUID NOT NULL REFERENCES players(id),
    reason TEXT NOT NULL,

    -- Dos modos: por fecha o por partidos. Al menos UNO debe estar presente.
    starts_at DATE NOT NULL,
    ends_at DATE,                       -- modo fecha
    matches_count INT,                  -- modo partidos
    matches_remaining INT,              -- decrementa al cerrar cédula CLOSED del equipo del jugador

    -- Estado calculable pero cacheado por performance
    is_active BOOLEAN NOT NULL DEFAULT true,
    deactivated_at TIMESTAMPTZ,         -- cuándo se desactivó
    deactivation_reason VARCHAR(30),    -- 'EXPIRED' | 'MATCHES_COMPLETED' | 'CANCELLED' | NULL

    -- Audit estándar
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by UUID REFERENCES users(id),
    last_modified_by UUID REFERENCES users(id),
    last_modified_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    sync_version BIGINT NOT NULL DEFAULT 1,
    is_deleted BOOLEAN NOT NULL DEFAULT false,

    CONSTRAINT chk_suspension_mode CHECK (ends_at IS NOT NULL OR matches_count IS NOT NULL),
    CONSTRAINT chk_matches_positive CHECK (matches_count IS NULL OR matches_count > 0),
    CONSTRAINT chk_matches_remaining CHECK (matches_remaining IS NULL OR matches_remaining >= 0),
    CONSTRAINT chk_deactivation_reason CHECK (
        deactivation_reason IS NULL OR
        deactivation_reason IN ('EXPIRED','MATCHES_COMPLETED','CANCELLED')
    )
);

CREATE INDEX idx_player_suspensions_owner_l1 ON player_suspensions(owner_l1_id);
CREATE INDEX idx_player_suspensions_player ON player_suspensions(player_id);
CREATE INDEX idx_player_suspensions_active ON player_suspensions(is_active) WHERE is_active = true;

-- Pivot: cuáles partidos contaron para esta suspensión (audit + idempotencia).
CREATE TABLE player_suspension_matches (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    suspension_id UUID NOT NULL REFERENCES player_suspensions(id) ON DELETE CASCADE,
    match_id UUID NOT NULL REFERENCES matches(id),
    applied_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    UNIQUE (suspension_id, match_id)  -- evitar doble conteo si la cédula se reabre y cierra
);

CREATE INDEX idx_player_suspension_matches_match ON player_suspension_matches(match_id);
