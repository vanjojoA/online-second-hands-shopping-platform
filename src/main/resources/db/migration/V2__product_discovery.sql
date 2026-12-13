-- Existing listings keep NULL for unspecified attributes.
ALTER TABLE product
    ADD COLUMN category_id BIGINT NULL,
    ADD COLUMN condition_level TINYINT NULL,
    ADD COLUMN original_price DECIMAL(10,2) NULL,
    ADD COLUMN trade_location VARCHAR(40) NULL,
    ADD INDEX idx_product_browse (status, category_id, condition_level, price);
