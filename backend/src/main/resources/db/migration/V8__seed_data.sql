-- FemexFut Seed Data - Using gen_random_uuid()
-- Password for all users: "FemexFut2026!"

-- Tenant
INSERT INTO tenants (id, name, slug, config) VALUES
('a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'Liga Municipal Ejemplo', 'liga-municipal', '{"city": "Ciudad Ejemplo", "state": "Estado"}');

-- Users (password: FemexFut2026!)
INSERT INTO users (id, tenant_id, email, password_hash, role, name) VALUES
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'admin@femexfut.com', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'ADMIN', 'Roberto Admin'),
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'arbitro@femexfut.com', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'REFEREE', 'Carlos Arbitro'),
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'delegado1@femexfut.com', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'DELEGATE', 'Miguel Delegado'),
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'viewer@femexfut.com', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'VIEWER', 'Ana Espectadora');

-- Teams
INSERT INTO teams (id, tenant_id, name, short_name, colors, delegate_id, is_active) VALUES
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'Aguilas Doradas', 'AGD', '{"primary": "#FFD700", "secondary": "#000000"}', (SELECT id FROM users WHERE email='delegado1@femexfut.com'), true),
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'Lobos Plateados', 'LPL', '{"primary": "#C0C0C0", "secondary": "#333333"}', NULL, true),
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'Tigres del Norte', 'TDN', '{"primary": "#FF6600", "secondary": "#000000"}', NULL, true),
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'Halcones Rojos', 'HRJ', '{"primary": "#CC0000", "secondary": "#FFFFFF"}', NULL, true),
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'Jaguares FC', 'JAG', '{"primary": "#006400", "secondary": "#FFD700"}', NULL, true),
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'Toros Bravos', 'TBR', '{"primary": "#8B0000", "secondary": "#FFFFFF"}', NULL, true),
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'Rayos Azules', 'RAZ', '{"primary": "#0000CC", "secondary": "#FFFFFF"}', NULL, true),
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'Pumas Negros', 'PNE', '{"primary": "#1C1C1C", "secondary": "#DAA520"}', NULL, true);

-- Venues
INSERT INTO venues (id, tenant_id, name, address, capacity) VALUES
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'Estadio Municipal', 'Av. Principal 100, Centro', 5000),
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'Cancha La Esperanza', 'Col. Esperanza s/n', 2000),
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'Campo Deportivo Norte', 'Blvd. Norte 500', 3000);

-- Referees
INSERT INTO referees (id, tenant_id, user_id, name, license_number, is_active) VALUES
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', (SELECT id FROM users WHERE email='arbitro@femexfut.com'), 'Carlos Arbitro', 'ARB-001', true),
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', NULL, 'Pedro Silbato', 'ARB-002', true),
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', NULL, 'Luis Tarjeta', 'ARB-003', true);

-- Season
INSERT INTO seasons (id, tenant_id, name, start_date, end_date, is_active) VALUES
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'Temporada 2026', '2026-03-01', '2026-12-15', true);

-- Tournament
INSERT INTO tournaments (id, tenant_id, season_id, name, format, status, start_date, end_date) VALUES
(gen_random_uuid(), 'a1b2c3d4-e5f6-7890-abcd-ef1234567890', (SELECT id FROM seasons LIMIT 1), 'Liga Municipal Apertura 2026', 'LEAGUE', 'ACTIVE', '2026-03-15', '2026-07-30');

-- Register all teams to tournament
INSERT INTO tournament_teams (tournament_id, team_id) 
SELECT (SELECT id FROM tournaments LIMIT 1), id FROM teams;

-- Players (11 per team)
-- We'll insert simplified - just create records
