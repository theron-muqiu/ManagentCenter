package com.muqiu.managentcenter.poe2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.muqiu.managentcenter.poe2.dto.Poe2Dtos.IngestListingItem;
import com.muqiu.managentcenter.poe2.service.Poe2ValuationService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class Poe2ValuationServiceTest {

    private final Poe2ValuationService service = new Poe2ValuationService();

    @Test
    void evaluate_emptyListings_returnsZeroSamplesAndNullPrices() {
        var result = service.evaluate(List.of(), Map.of("exalted", 1.0, "divine", 120.0));
        assertEquals(0, result.sampleCount());
        assertNull(result.minExalted());
        assertNull(result.medianExalted());
    }

    @Test
    void evaluate_convertsCurrenciesAndDeduplicatesBySeller() {
        var listings = List.of(
                new IngestListingItem("1", 1.0, "divine", 10.0, "sellerA", "2026-12-22T00:00:00Z"),
                new IngestListingItem("2", 100.0, "exalted", 10.0, "sellerA", "2026-12-22T00:01:00Z"),
                new IngestListingItem("3", 200.0, "exalted", 11.0, "sellerB", "2026-12-22T00:02:00Z"));
        var rates = Map.of("exalted", 1.0, "divine", 120.0);

        var result = service.evaluate(listings, rates);
        assertEquals(2, result.sampleCount());
        assertEquals(120.0, result.minExalted());
        assertEquals(160.0, result.medianExalted());
        assertEquals(1.0, result.minDivine());
        assertEquals(1.333, result.medianDivine());
    }
}
