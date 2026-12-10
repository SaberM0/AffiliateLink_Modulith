CREATE TABLE affiliate_participation (
    id UUID PRIMARY KEY,
    publisher_id BIGINT NOT NULL,
    campaign_id BIGINT NOT NULL,
    affiliate_code VARCHAR(16) NOT NULL,
    status VARCHAR(50) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_affiliate_participation_publisher_campaign
        UNIQUE (publisher_id, campaign_id),
    CONSTRAINT uk_affiliate_participation_affiliate_code
        UNIQUE (affiliate_code)
);

CREATE INDEX idx_affiliate_participation_campaign_id
    ON affiliate_participation (campaign_id);
