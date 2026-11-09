-- ==============================================================================
-- Migration Flyway V2 : Initialisation du schéma pour le module Offer et Event Publication
-- Module : offer (tables préfixées par 'offer_')
-- ==============================================================================

-- 1. Table des offres
CREATE TABLE offer_offres (
    id BIGSERIAL PRIMARY KEY,
    advertiser_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    description TEXT,
    landing_url VARCHAR(500) NOT NULL,
    niche VARCHAR(50) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_offer_offres_advertiser_id ON offer_offres (advertiser_id);
CREATE INDEX idx_offer_offres_niche ON offer_offres (niche);

-- 2. Table des tags (mots-clés en minuscules, uniques)
CREATE TABLE offer_tags (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(50) NOT NULL,
    CONSTRAINT uk_offer_tags_name UNIQUE (name)
);

CREATE INDEX idx_offer_tags_name ON offer_tags (name);

-- 3. Table de jointure ManyToMany entre Offres et Tags
CREATE TABLE offer_offre_tags (
    offre_id BIGINT NOT NULL,
    tag_id BIGINT NOT NULL,
    PRIMARY KEY (offre_id, tag_id),
    CONSTRAINT fk_offer_offre_tags_offre FOREIGN KEY (offre_id)
        REFERENCES offer_offres (id) ON DELETE CASCADE,
    CONSTRAINT fk_offer_offre_tags_tag FOREIGN KEY (tag_id)
        REFERENCES offer_tags (id) ON DELETE CASCADE
);

-- 4. Table des campagnes
CREATE TABLE offer_campaigns (
    id BIGSERIAL PRIMARY KEY,
    offre_id BIGINT NOT NULL,
    name VARCHAR(150) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    budget NUMERIC(12, 2) NOT NULL,
    payout_model VARCHAR(50) NOT NULL,
    payout_value NUMERIC(12, 2) NOT NULL,
    status VARCHAR(50) NOT NULL,
    CONSTRAINT fk_offer_campaigns_offre FOREIGN KEY (offre_id)
        REFERENCES offer_offres (id) ON DELETE CASCADE
);

CREATE INDEX idx_offer_campaigns_offre_id ON offer_campaigns (offre_id);
CREATE INDEX idx_offer_campaigns_status ON offer_campaigns (status);

-- 5. Table Event Publication pour Spring Modulith JPA Event Publication Registry
CREATE TABLE IF NOT EXISTS event_publication (
    id UUID PRIMARY KEY,
    listener_id VARCHAR(512) NOT NULL,
    event_type VARCHAR(512) NOT NULL,
    serialized_event TEXT NOT NULL,
    publication_date TIMESTAMP WITH TIME ZONE NOT NULL,
    completion_date TIMESTAMP WITH TIME ZONE
);

CREATE INDEX IF NOT EXISTS idx_event_publication_date ON event_publication (publication_date);
