-- =============================================================================
-- V2 — Agrega license_number a users (para usuarios con role=ARBITRO)
-- =============================================================================
--
-- Contexto: en el schema inicial dejamos `license_number` sólo en la pivote
-- `match_referees` (snapshot al momento de asignar). Pero el árbitro como
-- profesional tiene una licencia que lo identifica de forma persistente, no
-- relativa a un partido. Conviene tenerla en el user para:
--   * pre-llenar el formulario al asignarlo a un partido
--   * mostrarla en su perfil
--   * permitirle al admin filtrar/buscar por licencia
--
-- Sólo aplica para role=ARBITRO; para el resto queda NULL.
-- No se aplica un CHECK constraint porque ya hay varios y la regla la
-- aplica el código (creación/edición desde UserService).
-- =============================================================================

ALTER TABLE users
    ADD COLUMN license_number VARCHAR(50);

CREATE INDEX idx_users_license ON users(license_number) WHERE license_number IS NOT NULL;
