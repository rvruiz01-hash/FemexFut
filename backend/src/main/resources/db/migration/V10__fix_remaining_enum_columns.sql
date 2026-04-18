-- Fix remaining ENUM columns: convert to VARCHAR to match Exposed's varchar() declarations.
-- Same pattern as V9 (which already did it for users.role).
-- Postgres does NOT implicitly cast VARCHAR -> ENUM when JDBC sends parameters, so inserts/updates
-- fail with "column is of type X but expression is of type character varying".
--
-- Order matters:
--   1) DROP DEFAULT on columns whose default is stored as '<value>'::<enum_type>.
--      Without this, ALTER TYPE keeps the enum cast in the default expression, and DROP TYPE fails.
--   2) ALTER COLUMN TYPE to VARCHAR using an explicit cast.
--   3) SET DEFAULT with a plain string literal so the default no longer references the enum type.
--   4) DROP the now-orphaned ENUM types.

-- 1) Drop defaults that reference enum types
ALTER TABLE tournaments ALTER COLUMN format DROP DEFAULT;
ALTER TABLE tournaments ALTER COLUMN status DROP DEFAULT;
ALTER TABLE matches     ALTER COLUMN status DROP DEFAULT;

-- 2) Convert column types ENUM -> VARCHAR
ALTER TABLE players      ALTER COLUMN position TYPE VARCHAR(10) USING position::text;
ALTER TABLE tournaments  ALTER COLUMN format   TYPE VARCHAR(20) USING format::text;
ALTER TABLE tournaments  ALTER COLUMN status   TYPE VARCHAR(20) USING status::text;
ALTER TABLE matches      ALTER COLUMN status   TYPE VARCHAR(20) USING status::text;
ALTER TABLE match_events ALTER COLUMN type     TYPE VARCHAR(20) USING type::text;

-- 3) Re-apply defaults as plain VARCHAR literals
ALTER TABLE tournaments ALTER COLUMN format SET DEFAULT 'LEAGUE';
ALTER TABLE tournaments ALTER COLUMN status SET DEFAULT 'DRAFT';
ALTER TABLE matches     ALTER COLUMN status SET DEFAULT 'SCHEDULED';

-- 4) Drop orphaned ENUM types
DROP TYPE IF EXISTS player_position;
DROP TYPE IF EXISTS tournament_format;
DROP TYPE IF EXISTS tournament_status;
DROP TYPE IF EXISTS match_status;
DROP TYPE IF EXISTS event_type;
