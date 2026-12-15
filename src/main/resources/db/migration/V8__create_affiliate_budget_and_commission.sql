CREATE TABLE affiliate_campaign_budget (
    campaign_id BIGINT PRIMARY KEY,
    total_budget NUMERIC(12, 2) NOT NULL,
    remaining_budget NUMERIC(12, 2) NOT NULL,
    exhausted BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE affiliate_commission (
    id UUID PRIMARY KEY,
    campaign_id BIGINT NOT NULL,
    participation_id UUID NOT NULL,
    advertiser_id BIGINT NOT NULL,
    publisher_id BIGINT NOT NULL,
    click_id UUID NOT NULL,
    conversion_id UUID,
    amount NUMERIC(12, 2) NOT NULL,
    status VARCHAR(30) NOT NULL,
    rejection_reason VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    decided_at TIMESTAMPTZ,
    CONSTRAINT uk_commission_conversion UNIQUE (conversion_id),
    CONSTRAINT fk_commission_click FOREIGN KEY (click_id) REFERENCES affiliate_click (click_id),
    CONSTRAINT fk_commission_conversion FOREIGN KEY (conversion_id) REFERENCES affiliate_conversion (id)
);

CREATE INDEX idx_commission_campaign ON affiliate_commission (campaign_id);
CREATE INDEX idx_commission_participation ON affiliate_commission (participation_id);
CREATE INDEX idx_commission_publisher ON affiliate_commission (publisher_id);
CREATE INDEX idx_commission_advertiser ON affiliate_commission (advertiser_id);
CREATE UNIQUE INDEX uk_commission_cpc_click ON affiliate_commission (click_id) WHERE conversion_id IS NULL;
