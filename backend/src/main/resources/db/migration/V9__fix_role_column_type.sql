-- Fix role column: change from ENUM to VARCHAR
ALTER TABLE users ALTER COLUMN role TYPE VARCHAR(20);
