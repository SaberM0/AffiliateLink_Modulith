CREATE TABLE affiliate_conversion (
    id UUID PRIMARY KEY,
    click_id UUID NOT NULL,
    participation_id UUID NOT NULL,
    campaign_id BIGINT NOT NULL,
    advertiser_id BIGINT NOT NULL,
    publisher_id BIGINT NOT NULL,
    order_id VARCHAR(150) NOT NULL,
    conversion_type VARCHAR(30) NOT NULL,
    order_amount NUMERIC(12, 2),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_conversion_advertiser_order UNIQUE (advertiser_id, order_id),
    CONSTRAINT fk_conversion_click FOREIGN KEY (click_id) REFERENCES affiliate_click (click_id)
);

CREATE INDEX idx_conversion_campaign ON affiliate_conversion (campaign_id);
CREATE INDEX idx_conversion_participation ON affiliate_conversion (participation_id);
CREATE INDEX idx_conversion_click ON affiliate_conversion (click_id);
