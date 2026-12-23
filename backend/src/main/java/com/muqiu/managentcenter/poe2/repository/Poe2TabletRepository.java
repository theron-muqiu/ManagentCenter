package com.muqiu.managentcenter.poe2.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** PoE2 石板档位状态、汇率缓存与目录缓存仓储。 */
@Repository
public class Poe2TabletRepository {

    private final JdbcTemplate jdbc;

    public Poe2TabletRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<CatalogCacheRow> findCatalogCache(String catalogKey) {
        List<CatalogCacheRow> rows = jdbc.query(
                "SELECT catalog_key, source_name, payload_json, updated_at FROM poe2_tablet_catalog_cache WHERE catalog_key=?",
                (rs, idx) -> new CatalogCacheRow(
                        rs.getString("catalog_key"),
                        rs.getString("source_name"),
                        rs.getString("payload_json"),
                        toInstant(rs.getTimestamp("updated_at"))),
                catalogKey);
        return rows.stream().findFirst();
    }

    public void upsertCatalogCache(String catalogKey, String sourceName, String payloadJson, Instant updatedAt) {
        jdbc.update("""
                INSERT INTO poe2_tablet_catalog_cache(catalog_key, source_name, payload_json, updated_at)
                VALUES(?,?,?,?)
                ON DUPLICATE KEY UPDATE source_name=VALUES(source_name), payload_json=VALUES(payload_json), updated_at=VALUES(updated_at)
                """,
                catalogKey, sourceName, payloadJson, Timestamp.from(updatedAt));
    }

    public Optional<RateCacheRow> findRateCache(String rateKey) {
        List<RateCacheRow> rows = jdbc.query(
                "SELECT rate_key, rate_source, rates_json, fetched_at FROM poe2_currency_rate_cache WHERE rate_key=?",
                (rs, idx) -> new RateCacheRow(
                        rs.getString("rate_key"),
                        rs.getString("rate_source"),
                        rs.getString("rates_json"),
                        toInstant(rs.getTimestamp("fetched_at"))),
                rateKey);
        return rows.stream().findFirst();
    }

    public void upsertRateCache(String rateKey, String rateSource, String ratesJson, Instant fetchedAt) {
        jdbc.update("""
                INSERT INTO poe2_currency_rate_cache(rate_key, rate_source, rates_json, fetched_at)
                VALUES(?,?,?,?)
                ON DUPLICATE KEY UPDATE rate_source=VALUES(rate_source), rates_json=VALUES(rates_json), fetched_at=VALUES(fetched_at)
                """,
                rateKey, rateSource, ratesJson, Timestamp.from(fetchedAt));
    }

    public List<TierStateRow> findAllTierStates() {
        return jdbc.query("""
                SELECT tablet_code, mod_key, generation_type, mod_name, mod_desc, official_stat_id,
                       tier_key, tier_label, roll_min, roll_max, loaded, total_count, sample_count,
                       raw_listings_json, min_exalted, median_exalted, min_divine, median_divine,
                       last_loaded_at, updated_at
                FROM poe2_tablet_mod_tier_state
                """,
                (rs, idx) -> new TierStateRow(
                        rs.getString("tablet_code"),
                        rs.getString("mod_key"),
                        rs.getString("generation_type"),
                        rs.getString("mod_name"),
                        rs.getString("mod_desc"),
                        rs.getString("official_stat_id"),
                        rs.getString("tier_key"),
                        rs.getString("tier_label"),
                        getDoubleNullable(rs, "roll_min"),
                        getDoubleNullable(rs, "roll_max"),
                        rs.getBoolean("loaded"),
                        rs.getInt("total_count"),
                        rs.getInt("sample_count"),
                        rs.getString("raw_listings_json"),
                        getDoubleNullable(rs, "min_exalted"),
                        getDoubleNullable(rs, "median_exalted"),
                        getDoubleNullable(rs, "min_divine"),
                        getDoubleNullable(rs, "median_divine"),
                        toInstant(rs.getTimestamp("last_loaded_at")),
                        toInstant(rs.getTimestamp("updated_at"))));
    }

    public void upsertTierState(TierStateRow row) {
        jdbc.update("""
                INSERT INTO poe2_tablet_mod_tier_state(
                    tablet_code, mod_key, generation_type, mod_name, mod_desc, official_stat_id,
                    tier_key, tier_label, roll_min, roll_max, loaded, total_count, sample_count,
                    raw_listings_json, min_exalted, median_exalted, min_divine, median_divine,
                    last_loaded_at, updated_at)
                VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                ON DUPLICATE KEY UPDATE
                    generation_type=VALUES(generation_type),
                    mod_name=VALUES(mod_name),
                    mod_desc=VALUES(mod_desc),
                    official_stat_id=VALUES(official_stat_id),
                    tier_label=VALUES(tier_label),
                    roll_min=VALUES(roll_min),
                    roll_max=VALUES(roll_max),
                    loaded=VALUES(loaded),
                    total_count=VALUES(total_count),
                    sample_count=VALUES(sample_count),
                    raw_listings_json=VALUES(raw_listings_json),
                    min_exalted=VALUES(min_exalted),
                    median_exalted=VALUES(median_exalted),
                    min_divine=VALUES(min_divine),
                    median_divine=VALUES(median_divine),
                    last_loaded_at=VALUES(last_loaded_at),
                    updated_at=VALUES(updated_at)
                """,
                row.tabletCode(),
                row.modKey(),
                row.generationType(),
                row.modName(),
                row.modDesc(),
                row.officialStatId(),
                row.tierKey(),
                row.tierLabel(),
                row.rollMin(),
                row.rollMax(),
                row.loaded() ? 1 : 0,
                row.totalCount(),
                row.sampleCount(),
                row.rawListingsJson(),
                row.minExalted(),
                row.medianExalted(),
                row.minDivine(),
                row.medianDivine(),
                row.lastLoadedAt() != null ? Timestamp.from(row.lastLoadedAt()) : null,
                Timestamp.from(row.updatedAt()));
    }

    public void updateRecalculatedPrices(
            String tabletCode,
            String modKey,
            String tierKey,
            int sampleCount,
            Double minExalted,
            Double medianExalted,
            Double minDivine,
            Double medianDivine,
            Instant updatedAt) {
        jdbc.update("""
                UPDATE poe2_tablet_mod_tier_state
                SET sample_count=?, min_exalted=?, median_exalted=?, min_divine=?, median_divine=?, updated_at=?
                WHERE tablet_code=? AND mod_key=? AND tier_key=?
                """,
                sampleCount, minExalted, medianExalted, minDivine, medianDivine, Timestamp.from(updatedAt),
                tabletCode, modKey, tierKey);
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }

    private static Double getDoubleNullable(java.sql.ResultSet rs, String col) throws java.sql.SQLException {
        double val = rs.getDouble(col);
        return rs.wasNull() ? null : val;
    }

    public record CatalogCacheRow(String catalogKey, String sourceName, String payloadJson, Instant updatedAt) {}
    public record RateCacheRow(String rateKey, String rateSource, String ratesJson, Instant fetchedAt) {}
    public record TierStateRow(
            String tabletCode,
            String modKey,
            String generationType,
            String modName,
            String modDesc,
            String officialStatId,
            String tierKey,
            String tierLabel,
            Double rollMin,
            Double rollMax,
            boolean loaded,
            int totalCount,
            int sampleCount,
            String rawListingsJson,
            Double minExalted,
            Double medianExalted,
            Double minDivine,
            Double medianDivine,
            Instant lastLoadedAt,
            Instant updatedAt) {}
}
