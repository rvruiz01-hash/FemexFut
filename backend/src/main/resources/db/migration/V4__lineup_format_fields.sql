-- =============================================================================
-- V4 — Campos extra de formato para alineaciones (lineups).
-- =============================================================================
--
-- Heredados desde tournaments → matches al crear (POST) y al generar fixtures.
--   * substitutes_count          — cuántos suplentes debe llevar el equipo. NULL = libre.
--   * requires_backup_goalkeeper — si true, exige al menos un suplente que sea
--                                  GK (o marcado como portero suplente).
--   * min_staff_count            — mínimo de cuerpo técnico requerido en la alineación.
-- =============================================================================

-- Tournaments: defaults heredados al generar fixtures / crear partido
ALTER TABLE tournaments ADD COLUMN substitutes_count INT;
ALTER TABLE tournaments ADD COLUMN requires_backup_goalkeeper BOOLEAN NOT NULL DEFAULT true;
ALTER TABLE tournaments ADD COLUMN min_staff_count INT NOT NULL DEFAULT 1;

ALTER TABLE tournaments ADD CONSTRAINT chk_tournaments_subs_count
    CHECK (substitutes_count IS NULL OR substitutes_count BETWEEN 0 AND 15);
ALTER TABLE tournaments ADD CONSTRAINT chk_tournaments_min_staff
    CHECK (min_staff_count BETWEEN 0 AND 20);

-- Default razonable para data legacy
UPDATE tournaments SET substitutes_count = 7 WHERE substitutes_count IS NULL;

-- Matches: override por partido (heredan del torneo si no override)
ALTER TABLE matches ADD COLUMN substitutes_count INT;
ALTER TABLE matches ADD COLUMN requires_backup_goalkeeper BOOLEAN NOT NULL DEFAULT true;
ALTER TABLE matches ADD COLUMN min_staff_count INT NOT NULL DEFAULT 1;

ALTER TABLE matches ADD CONSTRAINT chk_matches_subs_count
    CHECK (substitutes_count IS NULL OR substitutes_count BETWEEN 0 AND 15);
ALTER TABLE matches ADD CONSTRAINT chk_matches_min_staff
    CHECK (min_staff_count BETWEEN 0 AND 20);

UPDATE matches SET substitutes_count = 7 WHERE substitutes_count IS NULL;
