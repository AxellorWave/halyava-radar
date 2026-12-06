package org.halyavaradar.core.source.cheapshark;

import org.halyavaradar.config.JsonMapperFactory;
import org.halyavaradar.core.http.ApiHttpClient;
import org.halyavaradar.core.model.ApiRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CheapSharkSourceTest {
    private final ApiHttpClient http = mock(ApiHttpClient.class);
    private final JsonMapper mapper = JsonMapperFactory.create();
    private final URI stores = URI.create("https://www.cheapshark.com/api/1.0/stores");
    private final URI deals = URI.create("https://www.cheapshark.com/api/1.0/deals?upperPrice=0");
    private final URI detail = URI.create("https://www.cheapshark.com/api/1.0/deals?id=1");
    private final CheapSharkSource source = new CheapSharkSource(http, new CheapSharkMapper(mapper), mapper,
            Clock.systemUTC());

    static Stream<Arguments> params() {
        Map<String, String> discounts = new LinkedHashMap<>();
        discounts.put("storeID", "7");
        discounts.put("upperPrice", "10");
        return Stream.of(
                Arguments.of(discounts, "https://www.cheapshark.com/api/1.0/deals?storeID=7&upperPrice=10"),
                Arguments.of(Map.of("upperPrice", "0"), "https://www.cheapshark.com/api/1.0/deals?upperPrice=0"));
    }

    @ParameterizedTest
    @MethodSource("params")
    void requestDealsWithParams(Map<String, String> params, String expected) {
        when(http.get(any(), anyMap())).thenReturn("[]");

        assertTrue(source.fetch(params).isEmpty());
        verify(http).get(eq(URI.create(expected)), anyMap());
    }

    @Test
    void fetchDiscountDeal() {
        when(http.get(eq(stores), anyMap())).thenReturn("[]");
        when(http.get(eq(deals), anyMap())).thenReturn("[{\"dealID\":\"1\"}]");
        when(http.get(eq(detail), anyMap())).thenReturn("""
                {"gameInfo":{"name":"Game","salePrice":"1.99","retailPrice":"10.00"}}
                """);

        List<ApiRecord> records = source.fetch(Map.of("upperPrice", "0"));

        assertEquals(1, records.size());
        assertEquals("Game", records.getFirst().title());
        assertEquals("DISCOUNT", records.getFirst().data().get("type").asString());
    }

    @Test
    void skipDealWithoutDiscount() {
        when(http.get(eq(stores), anyMap())).thenReturn("[]");
        when(http.get(eq(deals), anyMap())).thenReturn("[{\"dealID\":\"1\"}]");
        when(http.get(eq(detail), anyMap())).thenReturn("""
                {"gameInfo":{"name":"Game","salePrice":"10","retailPrice":"10"}}
                """);

        assertTrue(source.fetch(Map.of("upperPrice", "0")).isEmpty());
    }
}
