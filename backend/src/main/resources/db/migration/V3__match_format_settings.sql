-- =============================================================================
-- V3 — Selectores de formato de partido en torneos y matches
-- =============================================================================
--
-- Agrega 3 settings que viven tanto a nivel torneo (defaults heredados por
-- todos sus partidos) como a nivel match (override por partido):
--   * starters_per_team — cantidad de titulares por equipo (5..11). NULL = libre.
--   * substitutions     — política de sustituciones ('1','2','3','MORE_THAN_3','UNLIMITED').
--                          MORE_THAN_3 = sin tope pero SIN reingreso.
--                          UNLIMITED   = sin tope y CON reingreso.
--   * period_minutes    — duración por tiempo en minutos (15..45). 2 tiempos iguales.
--
-- Al generar fixtures o crear un match manual, el backend hereda los valores
-- del torneo. Después se pueden editar por partido.
-- =============================================================================

-- 1. Tournaments: defaults heredados por sus partidos.
ALTER TABLE tournaments ADD COLUMN starters_per_team INT;
ALTER TABLE tournaments ADD COLUMN substitutions VARCHAR(20) NOT NULL DEFAULT '3';
ALTER TABLE tournaments ADD COLUMN period_minutes INT NOT NULL DEFAULT 45;

ALTER TABLE tournaments
    ADD CONSTRAINT chk_tournaments_starters CHECK (starters_per_team IS NULL OR starters_per_team BETWEEN 5 AND 11);
ALTER TABLE tournaments
    ADD CONSTRAINT chk_tournaments_subs CHECK (substitutions IN ('1','2','3','MORE_THAN_3','UNLIMITED'));
ALTER TABLE tournaments
    ADD CONSTRAINT chk_tournaments_period CHECK (period_minutes BETWEEN 15 AND 45);

-- Default sensato para torneos existentes: 11v11 (NULL en starters_per_team
-- significa libre; preferimos un valor explícito para data legacy).
UPDATE tournaments SET starters_per_team = 11 WHERE starters_per_team IS NULL;

-- 2. Matches: override por partido. Defaults vienen del torneo al crear/generar.
ALTER TABLE matches ADD COLUMN starters_per_team INT;
ALTER TABLE matches ADD COLUMN substitutions VARCHAR(20) NOT NULL DEFAULT '3';
ALTER TABLE matches ADD COLUMN period_minutes INT NOT NULL DEFAULT 45;

ALTER TABLE matches
    ADD CONSTRAINT chk_matches_starters CHECK (starters_per_team IS NULL OR starters_per_team BETWEEN 5 AND 11);
ALTER TABLE matches
    ADD CONSTRAINT chk_matches_subs CHECK (substitutions IN ('1','2','3','MORE_THAN_3','UNLIMITED'));
ALTER TABLE matches
    ADD CONSTRAINT chk_matches_period CHECK (period_minutes BETWEEN 15 AND 45);

-- Backfill matches existentes con defaults razonables.
UPDATE matches SET starters_per_team = 11 WHERE starters_per_team IS NULL;
