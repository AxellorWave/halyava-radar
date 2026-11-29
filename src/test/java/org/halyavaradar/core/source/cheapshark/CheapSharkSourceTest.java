package org.halyavaradar.core.source.cheapshark;

import org.halyavaradar.config.JsonMapperFactory;
import org.halyavaradar.core.http.ApiHttpClient;
import org.halyavaradar.core.model.ApiRecord;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.Clock;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CheapSharkSourceTest {
    private final ApiHttpClient http = mock(ApiHttpClient.class);
    private final JsonMapper mapper = JsonMapperFactory.create();
    private final URI discounts = URI.create("https://example.com/discounts");
    private final URI free = URI.create("https://example.com/free");
    private final URI stores = URI.create("https://www.cheapshark.com/api/1.0/stores");
    private final URI detail = URI.create("https://www.cheapshark.com/api/1.0/deals?id=1");
    private final CheapSharkSource source = new CheapSharkSource(http, new CheapSharkMapper(mapper), mapper,
            discounts, free, Clock.systemUTC());

    @Test
    void fetchDuplicateDealOnlyOnce() {
        when(http.get(eq(stores), anyMap())).thenReturn("[]");
        when(http.get(eq(discounts), anyMap())).thenReturn("[{\"dealID\":\"1\"}]");
        when(http.get(eq(free), anyMap())).thenReturn("[{\"dealID\":\"1\"}]");
        when(http.get(eq(detail), anyMap())).thenReturn("""
                {"gameInfo":{"name":"Game","salePrice":"1.99","retailPrice":"10.00"}}
                """);

        List<ApiRecord> records = source.fetch();

        assertEquals(1, records.size());
        assertEquals("Game", records.getFirst().title());
        assertEquals("DISCOUNT", records.getFirst().data().get("type").asString());
        verify(http).get(eq(detail), anyMap());
    }

    @Test
    void skipDealWithoutDiscount() {
        when(http.get(eq(stores), anyMap())).thenReturn("[]");
        when(http.get(eq(discounts), anyMap())).thenReturn("[{\"dealID\":\"1\"}]");
        when(http.get(eq(free), anyMap())).thenReturn("[]");
        when(http.get(eq(detail), anyMap())).thenReturn("""
                {"gameInfo":{"name":"Game","salePrice":"10","retailPrice":"10"}}
                """);

        assertTrue(source.fetch().isEmpty());
    }
}
