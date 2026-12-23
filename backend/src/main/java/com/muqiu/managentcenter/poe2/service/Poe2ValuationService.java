package com.muqiu.managentcenter.poe2.service;

import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.IngestListingItem;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

/** PoE2 原始标价换算与去极值统计服务。 */
@Service
public class Poe2ValuationService {

    private static final double DEFAULT_TRIM_LOW_RATIO = 0.1;

    public ComputedValuation evaluate(List<IngestListingItem> listings, Map<String, Double> ratesToExalted) {
        if (listings == null || listings.isEmpty()) {
            return new ComputedValuation(0, null, null, null, null);
        }
        Map<String, IngestListingItem> seenAccounts = new LinkedHashMap<>();
        List<Double> pricesInExalted = new ArrayList<>();

        for (IngestListingItem item : listings) {
            if (item == null || item.amount() == null || item.amount() <= 0) {
                continue;
            }
            String account = item.sellerAccount() != null ? item.sellerAccount().trim() : "";
            if (!account.isBlank()) {
                if (seenAccounts.containsKey(account)) {
                    continue;
                }
                seenAccounts.put(account, item);
            }
            String currency = (item.currency() == null || item.currency().isBlank())
                    ? "exalted"
                    : item.currency().trim().toLowerCase(Locale.ROOT);
            double rate = ratesToExalted.getOrDefault(currency, 1.0);
            if (rate <= 0) {
                rate = 1.0;
            }
            pricesInExalted.add(item.amount() * rate);
        }

        if (pricesInExalted.isEmpty()) {
            return new ComputedValuation(0, null, null, null, null);
        }

        pricesInExalted.sort(Comparator.naturalOrder());
        List<Double> cleaned = trimLow(pricesInExalted, DEFAULT_TRIM_LOW_RATIO);
        if (cleaned.isEmpty()) {
            return new ComputedValuation(0, null, null, null, null);
        }

        double minEx = round2(cleaned.get(0));
        double medEx = round2(percentile(cleaned, 0.50));
        double divineRate = ratesToExalted.getOrDefault("divine", 120.0);
        Double minDiv = divineRate > 0 ? round3(minEx / divineRate) : null;
        Double medDiv = divineRate > 0 ? round3(medEx / divineRate) : null;

        return new ComputedValuation(cleaned.size(), minEx, medEx, minDiv, medDiv);
    }

    private static List<Double> trimLow(List<Double> sorted, double trimLowRatio) {
        if (sorted.size() < 5 || trimLowRatio <= 0.0) {
            return sorted;
        }
        int drop = (int) Math.floor(sorted.size() * Math.min(0.4, trimLowRatio));
        if (drop <= 0 || drop >= sorted.size()) {
            return sorted;
        }
        return sorted.subList(drop, sorted.size());
    }

    private static double percentile(List<Double> sorted, double p) {
        if (sorted.size() == 1) {
            return sorted.get(0);
        }
        double idx = p * (sorted.size() - 1);
        int lo = (int) Math.floor(idx);
        int hi = (int) Math.ceil(idx);
        if (lo == hi) {
            return sorted.get(lo);
        }
        double weight = idx - lo;
        return sorted.get(lo) * (1.0 - weight) + sorted.get(hi) * weight;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    public record ComputedValuation(
            int sampleCount,
            Double minExalted,
            Double medianExalted,
            Double minDivine,
            Double medianDivine) {}
}
