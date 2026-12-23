CREATE TABLE IF NOT EXISTS poe2_tablet_catalog_cache (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    catalog_key VARCHAR(64) NOT NULL UNIQUE,
    source_name VARCHAR(64) NOT NULL,
    payload_json LONGTEXT NOT NULL,
    updated_at DATETIME(3) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS poe2_currency_rate_cache (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    rate_key VARCHAR(64) NOT NULL UNIQUE,
    rate_source VARCHAR(64) NOT NULL,
    rates_json TEXT NOT NULL,
    fetched_at DATETIME(3) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS poe2_tablet_mod_tier_state (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tablet_code VARCHAR(32) NOT NULL,
    mod_key VARCHAR(160) NOT NULL,
    generation_type VARCHAR(16) NOT NULL,
    mod_name VARCHAR(128) NULL,
    mod_desc VARCHAR(512) NULL,
    official_stat_id VARCHAR(128) NULL,
    tier_key VARCHAR(16) NOT NULL,
    tier_label VARCHAR(32) NOT NULL,
    roll_min DOUBLE NULL,
    roll_max DOUBLE NULL,
    loaded TINYINT(1) NOT NULL DEFAULT 0,
    total_count INT NOT NULL DEFAULT 0,
    sample_count INT NOT NULL DEFAULT 0,
    raw_listings_json LONGTEXT NULL,
    min_exalted DOUBLE NULL,
    median_exalted DOUBLE NULL,
    min_divine DOUBLE NULL,
    median_divine DOUBLE NULL,
    last_loaded_at DATETIME(3) NULL,
    updated_at DATETIME(3) NOT NULL,
    UNIQUE KEY uk_poe2_tablet_mod_tier (tablet_code, mod_key, tier_key),
    KEY idx_poe2_tablet_code (tablet_code, mod_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
