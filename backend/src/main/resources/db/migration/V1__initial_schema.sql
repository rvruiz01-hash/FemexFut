-- =============================================================================
-- V1 — SCHEMA INICIAL: modelo de roles y multi-tenancy por ADMIN_L1
-- =============================================================================
--
-- Historia: el proyecto tenía migrations V1..V10 con un modelo multi-tenant
-- basado en una tabla `tenants`. En 2026-04 se refactorizó al modelo actual
-- (tenant = ADMIN_L1 user) y se reseteó Flyway dado que estábamos en dev sin
-- data productiva. Este V1 reemplaza todo el histórico anterior.
-- Los DROP IF EXISTS de abajo permiten que la migración sea idempotente incluso
-- si se corre sobre una DB con schema viejo todavía presente.
--
-- Modelo nuevo:
--
--   SUPER_ADMIN (nosotros) ── crea ──> ADMIN_L1 (tenant/organización)
--                                          │
--                                          │ crea (exclusivo L1)
--                                          ▼
--                                       ADMIN_L2 (operativo)
--                                          │
--                                          │ crea (NO crea más admins)
--                                          ▼
--                                    DT / ARBITRO / VISOR
--
-- REGLA CLAVE: el "tenant" real es el ADMIN_L1. Todas las entidades de negocio
-- tienen FK `owner_l1_id -> users(id)` apuntando al ADMIN_L1 dueño de esa data.
-- Todos los L2s bajo un L1 comparten EXACTAMENTE la misma vista de datos.
--
-- Detalles completos del modelo: docs/ARCHITECTURE_ROLES.md
-- =============================================================================

-- -----------------------------------------------------------------------------
-- STEP 1: WIPE — eliminar todas las tablas y tipos previos
-- -----------------------------------------------------------------------------
DROP TABLE IF EXISTS match_events CASCADE;
DROP TABLE IF EXISTS matches CASCADE;
DROP TABLE IF EXISTS referees CASCADE;
DROP TABLE IF EXISTS venues CASCADE;
DROP TABLE IF EXISTS tournament_teams CASCADE;
DROP TABLE IF EXISTS tournaments CASCADE;
DROP TABLE IF EXISTS seasons CASCADE;
DROP TABLE IF EXISTS players CASCADE;
DROP TABLE IF EXISTS teams CASCADE;
DROP TABLE IF EXISTS users CASCADE;
DROP TABLE IF EXISTS tenants CASCADE;

DROP TYPE IF EXISTS event_type CASCADE;
DROP TYPE IF EXISTS match_status CASCADE;
DROP TYPE IF EXISTS tournament_status CASCADE;
DROP TYPE IF EXISTS tournament_format CASCADE;
DROP TYPE IF EXISTS player_position CASCADE;
DROP TYPE IF EXISTS user_role CASCADE;

-- -----------------------------------------------------------------------------
-- STEP 2: ENUMS (como VARCHAR + CHECK — ya aprendimos la lección con V9/V10)
-- -----------------------------------------------------------------------------
-- Nota: no usamos CREATE TYPE ENUM porque Exposed + Flyway nos dieron dolores
-- de cabeza antes. VARCHAR + CHECK constraint es más flexible.

-- -----------------------------------------------------------------------------
-- STEP 3: USERS — el corazón del modelo
-- -----------------------------------------------------------------------------
-- Jerarquía codificada en la propia tabla:
--   * role: qué tipo de usuario es
--   * parent_user_id: quién lo creó (audit jerárquico)
--   * owner_l1_id: a qué "tenant" pertenece (NULL sólo para SUPER_ADMIN)
--        - para ADMIN_L1: se auto-referencia (owner_l1_id = id)
--        - para L2/DT/ARBITRO/VISOR: apunta al ADMIN_L1 de su organización
--   * organization_name/slug/logo: sólo relevantes para ADMIN_L1 (branding)
--   * is_active: TRUE=operativo, FALSE=inhabilitado (oculta data + bloquea login)
-- -----------------------------------------------------------------------------
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    -- identidad
    email VARCHAR(255) UNIQUE NOT NULL,
    password_hash TEXT NOT NULL,
    name VARCHAR(200) NOT NULL,
    avatar_url TEXT,

    -- jerarquía / tenancy
    role VARCHAR(20) NOT NULL,
    parent_user_id UUID REFERENCES users(id),   -- quién creó este usuario
    owner_l1_id UUID REFERENCES users(id),      -- tenant al que pertenece
                                                -- (NULL sólo para SUPER_ADMIN)

    -- branding de organización (sólo ADMIN_L1)
    organization_name VARCHAR(200),
    organization_slug VARCHAR(100) UNIQUE,
    organization_logo_url TEXT,

    -- estado
    is_active BOOLEAN NOT NULL DEFAULT true,

    -- sesión
    refresh_token TEXT,
    refresh_token_expiry TIMESTAMPTZ,

    -- audit trail
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by UUID REFERENCES users(id),
    last_modified_by UUID REFERENCES users(id),
    last_modified_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    -- sync
    sync_version BIGINT NOT NULL DEFAULT 1,
    is_deleted BOOLEAN NOT NULL DEFAULT false,

    CONSTRAINT chk_users_role CHECK (
        role IN ('SUPER_ADMIN', 'ADMIN_L1', 'ADMIN_L2', 'DT', 'ARBITRO', 'VISOR')
    ),
    -- Super admin no tiene owner; el resto sí
    CONSTRAINT chk_users_owner_required CHECK (
        (role = 'SUPER_ADMIN' AND owner_l1_id IS NULL) OR
        (role <> 'SUPER_ADMIN' AND owner_l1_id IS NOT NULL)
    ),
    -- Branding de organización sólo para ADMIN_L1
    CONSTRAINT chk_users_org_only_l1 CHECK (
        (role = 'ADMIN_L1') OR
        (organization_name IS NULL AND organization_slug IS NULL AND organization_logo_url IS NULL)
    )
);

CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_owner_l1 ON users(owner_l1_id);
CREATE INDEX idx_users_role ON users(role);
CREATE INDEX idx_users_parent ON users(parent_user_id);

-- -----------------------------------------------------------------------------
-- STEP 4: TOURNAMENTS — scope por owner_l1_id
-- -----------------------------------------------------------------------------
CREATE TABLE tournaments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_l1_id UUID NOT NULL REFERENCES users(id),

    name VARCHAR(200) NOT NULL,
    format VARCHAR(20) NOT NULL DEFAULT 'LEAGUE',
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    start_date DATE,
    end_date DATE,
    rules JSONB NOT NULL DEFAULT '{"points_win": 3, "points_draw": 1, "points_loss": 0}',

    -- audit
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by UUID REFERENCES users(id),
    last_modified_by UUID REFERENCES users(id),
    last_modified_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    -- sync
    sync_version BIGINT NOT NULL DEFAULT 1,
    is_deleted BOOLEAN NOT NULL DEFAULT false,

    CONSTRAINT chk_tournaments_format CHECK (format IN ('LEAGUE','KNOCKOUT','GROUP_STAGE')),
    CONSTRAINT chk_tournaments_status CHECK (status IN ('DRAFT','ACTIVE','FINISHED','CANCELLED'))
);

CREATE INDEX idx_tournaments_owner_l1 ON tournaments(owner_l1_id);
CREATE INDEX idx_tournaments_status ON tournaments(status);
CREATE INDEX idx_tournaments_sync ON tournaments(sync_version);

-- -----------------------------------------------------------------------------
-- STEP 5: TEAMS — pertenece a UN SOLO torneo (regla de negocio)
-- -----------------------------------------------------------------------------
-- Si querés el mismo equipo en dos torneos, se usa la feature "replicar"
-- que crea un nuevo registro Team con los mismos datos (incluye jugadores).
-- -----------------------------------------------------------------------------
CREATE TABLE teams (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_l1_id UUID NOT NULL REFERENCES users(id),
    tournament_id UUID NOT NULL REFERENCES tournaments(id),

    name VARCHAR(200) NOT NULL,
    short_name VARCHAR(10),
    logo_url TEXT,
    colors JSONB NOT NULL DEFAULT '{}',

    -- audit
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by UUID REFERENCES users(id),
    last_modified_by UUID REFERENCES users(id),
    last_modified_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    -- sync
    sync_version BIGINT NOT NULL DEFAULT 1,
    is_deleted BOOLEAN NOT NULL DEFAULT false
);

CREATE INDEX idx_teams_owner_l1 ON teams(owner_l1_id);
CREATE INDEX idx_teams_tournament ON teams(tournament_id);
CREATE INDEX idx_teams_sync ON teams(sync_version);

-- -----------------------------------------------------------------------------
-- STEP 6: PLAYERS
-- -----------------------------------------------------------------------------
CREATE TABLE players (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_l1_id UUID NOT NULL REFERENCES users(id),
    team_id UUID NOT NULL REFERENCES teams(id),

    name VARCHAR(200) NOT NULL,
    jersey_number INTEGER,
    position VARCHAR(10) NOT NULL,
    birth_date DATE,
    photo_url TEXT,
    curp VARCHAR(18),  -- CURP no es globalmente único: un mismo jugador puede
                       -- existir en múltiples equipos/torneos (replicado).
                       -- Se valida unicidad dentro del mismo torneo en código.

    -- audit
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by UUID REFERENCES users(id),
    last_modified_by UUID REFERENCES users(id),
    last_modified_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    -- sync
    sync_version BIGINT NOT NULL DEFAULT 1,
    is_deleted BOOLEAN NOT NULL DEFAULT false,

    CONSTRAINT chk_players_position CHECK (position IN ('GK','DEF','MID','FWD'))
);

CREATE INDEX idx_players_owner_l1 ON players(owner_l1_id);
CREATE INDEX idx_players_team ON players(team_id);
CREATE INDEX idx_players_curp ON players(curp) WHERE curp IS NOT NULL;
CREATE INDEX idx_players_sync ON players(sync_version);

-- -----------------------------------------------------------------------------
-- STEP 7: VENUES
-- -----------------------------------------------------------------------------
CREATE TABLE venues (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_l1_id UUID NOT NULL REFERENCES users(id),

    name VARCHAR(200) NOT NULL,
    address TEXT,
    capacity INTEGER,
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,

    -- audit
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by UUID REFERENCES users(id),
    last_modified_by UUID REFERENCES users(id),
    last_modified_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    -- sync
    sync_version BIGINT NOT NULL DEFAULT 1,
    is_deleted BOOLEAN NOT NULL DEFAULT false
);

CREATE INDEX idx_venues_owner_l1 ON venues(owner_l1_id);

-- -----------------------------------------------------------------------------
-- STEP 8: MATCHES
-- -----------------------------------------------------------------------------
-- Nota: se eliminó la FK directa a `referees` de la tabla vieja.
-- Los árbitros ahora viven en la pivote `match_referees` (hasta 3 por partido).
-- -----------------------------------------------------------------------------
CREATE TABLE matches (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_l1_id UUID NOT NULL REFERENCES users(id),
    tournament_id UUID NOT NULL REFERENCES tournaments(id),

    home_team_id UUID NOT NULL REFERENCES teams(id),
    away_team_id UUID NOT NULL REFERENCES teams(id),
    venue_id UUID REFERENCES venues(id),

    match_date TIMESTAMPTZ NOT NULL,
    matchday INTEGER,
    status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    home_score INTEGER NOT NULL DEFAULT 0,
    away_score INTEGER NOT NULL DEFAULT 0,
    notes TEXT,

    -- audit
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by UUID REFERENCES users(id),
    last_modified_by UUID REFERENCES users(id),
    last_modified_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    -- sync
    sync_version BIGINT NOT NULL DEFAULT 1,
    is_deleted BOOLEAN NOT NULL DEFAULT false,

    CONSTRAINT chk_matches_status CHECK (status IN ('SCHEDULED','LIVE','FINISHED','POSTPONED','CANCELLED')),
    CONSTRAINT chk_matches_different_teams CHECK (home_team_id <> away_team_id)
);

CREATE INDEX idx_matches_owner_l1 ON matches(owner_l1_id);
CREATE INDEX idx_matches_tournament ON matches(tournament_id);
CREATE INDEX idx_matches_date ON matches(match_date);
CREATE INDEX idx_matches_sync ON matches(sync_version);

-- -----------------------------------------------------------------------------
-- STEP 9: MATCH_EVENTS
-- -----------------------------------------------------------------------------
CREATE TABLE match_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id UUID NOT NULL REFERENCES matches(id),
    type VARCHAR(20) NOT NULL,
    player_id UUID REFERENCES players(id),
    team_id UUID NOT NULL REFERENCES teams(id),
    minute INTEGER NOT NULL,
    extra_data JSONB NOT NULL DEFAULT '{}',

    -- audit
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by UUID REFERENCES users(id),
    last_modified_by UUID REFERENCES users(id),
    last_modified_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    -- sync
    sync_version BIGINT NOT NULL DEFAULT 1,
    is_deleted BOOLEAN NOT NULL DEFAULT false,

    CONSTRAINT chk_match_events_type CHECK (
        type IN ('GOAL','OWN_GOAL','PENALTY_SCORED','PENALTY_MISSED',
                 'YELLOW_CARD','RED_CARD','SECOND_YELLOW','SUBSTITUTION','INJURY')
    )
);

CREATE INDEX idx_match_events_match ON match_events(match_id);
CREATE INDEX idx_match_events_player ON match_events(player_id);

-- -----------------------------------------------------------------------------
-- STEP 10: PIVOTES DE ASIGNACIÓN
-- -----------------------------------------------------------------------------

-- DT_TEAMS: un DT puede tener uno o varios equipos asignados
CREATE TABLE dt_teams (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id),     -- DT (role=DT)
    team_id UUID NOT NULL REFERENCES teams(id),
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    assigned_by UUID REFERENCES users(id),          -- audit: quién lo asignó
    UNIQUE (user_id, team_id)
);

CREATE INDEX idx_dt_teams_user ON dt_teams(user_id);
CREATE INDEX idx_dt_teams_team ON dt_teams(team_id);

-- VISOR_TOURNAMENTS: un visor ve sólo los torneos que le asignen
CREATE TABLE visor_tournaments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id),     -- visor (role=VISOR)
    tournament_id UUID NOT NULL REFERENCES tournaments(id),
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    assigned_by UUID REFERENCES users(id),
    UNIQUE (user_id, tournament_id)
);

CREATE INDEX idx_visor_tournaments_user ON visor_tournaments(user_id);
CREATE INDEX idx_visor_tournaments_tournament ON visor_tournaments(tournament_id);

-- MATCH_REFEREES: hasta 3 árbitros por partido (central + 2 asistentes).
-- Un árbitro puede no tener cuenta (user_id NULL) — en ese caso sólo hay nombre.
-- Al menos uno de (user_id, name) debe estar presente.
CREATE TABLE match_referees (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id UUID NOT NULL REFERENCES matches(id),
    user_id UUID REFERENCES users(id),  -- NULL si árbitro sin login
    name VARCHAR(200),                  -- fallback si user_id es NULL
    role VARCHAR(20) NOT NULL,
    license_number VARCHAR(50),
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    assigned_by UUID REFERENCES users(id),

    CONSTRAINT chk_match_referees_role CHECK (role IN ('CENTRAL','ASSISTANT_1','ASSISTANT_2')),
    CONSTRAINT chk_match_referees_identity CHECK (user_id IS NOT NULL OR name IS NOT NULL),
    -- Un partido tiene como máximo UN árbitro por rol
    UNIQUE (match_id, role)
);

CREATE INDEX idx_match_referees_match ON match_referees(match_id);
CREATE INDEX idx_match_referees_user ON match_referees(user_id) WHERE user_id IS NOT NULL;

-- =============================================================================
-- STEP 11: SEED MÍNIMO — sólo el super admin
-- =============================================================================
-- Los ADMIN_L1 se crean desde la UI del super admin.
-- Los L2, DT, árbitros, visores se crean cascada abajo.
--
-- Credenciales del super admin:
--   email:    super@femexfut.com
--   password: AdminFemexFut2026!
-- =============================================================================

INSERT INTO users (id, email, password_hash, name, role, owner_l1_id, is_active)
VALUES (
    gen_random_uuid(),
    'super@femexfut.com',
    '$2b$10$I9ZXFuL9UqJzaHqrhKXXweQfcF/vZ9pf1C2HHbdGLAX6dh2jBD0bW',  -- AdminFemexFut2026!
    'Super Admin',
    'SUPER_ADMIN',
    NULL,
    true
);
