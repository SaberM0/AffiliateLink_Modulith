CREATE TABLE affiliate_click (
    id UUID PRIMARY KEY,
    participation_id UUID NOT NULL,
    campaign_id BIGINT NOT NULL,
    advertiser_id BIGINT NOT NULL,
    ip_hash VARCHAR(64) NOT NULL,
    click_id UUID NOT NULL,
    billable BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_click_click_id UNIQUE (click_id)
);

CREATE INDEX ix_click_part_ip_billable_time
    ON affiliate_click (participation_id, ip_hash, billable, created_at);

CREATE INDEX ix_click_campaign
    ON affiliate_click (campaign_id);
