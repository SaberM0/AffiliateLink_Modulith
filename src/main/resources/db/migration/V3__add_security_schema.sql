-- ==============================================================================
-- Migration Flyway V3 : Ajout de la sécurité (mots de passe, rôles, admins, refresh tokens)
-- ==============================================================================

-- 1. Ajout des champs password (hash BCrypt) et role sur la table profile_profiles
ALTER TABLE profile_profiles
    ADD COLUMN password VARCHAR(255) NOT NULL DEFAULT '',
    ADD COLUMN role VARCHAR(50) NOT NULL DEFAULT 'PUBLISHER';

ALTER TABLE profile_profiles
    ALTER COLUMN password DROP DEFAULT,
    ALTER COLUMN role DROP DEFAULT;

CREATE INDEX idx_profile_profiles_role ON profile_profiles (role);

-- 2. Table fille pour les Administrateurs (héritage JOINED)
CREATE TABLE profile_admins (
    id BIGINT PRIMARY KEY,
    CONSTRAINT fk_profile_admins_profile FOREIGN KEY (id)
        REFERENCES profile_profiles (id) ON DELETE CASCADE
);

-- 3. Table des Refresh Tokens (module security, découplée de profile par profile_id logique)
CREATE TABLE security_refresh_tokens (
    id BIGSERIAL PRIMARY KEY,
    token VARCHAR(255) NOT NULL,
    profile_id BIGINT NOT NULL,
    expiry_date TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_security_refresh_tokens_token UNIQUE (token)
);

CREATE INDEX idx_security_refresh_tokens_profile_id ON security_refresh_tokens (profile_id);
CREATE INDEX idx_security_refresh_tokens_token ON security_refresh_tokens (token);
