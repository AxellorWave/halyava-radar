package org.halyavaradar.core.source.kursrublya;

import org.halyavaradar.config.JsonMapperFactory;
import org.halyavaradar.core.http.ApiHttpClient;
import org.halyavaradar.core.model.ApiRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class KursRublyaSourceTest {
    private final ApiHttpClient http = mock(ApiHttpClient.class);
    private final JsonMapper mapper = JsonMapperFactory.create();
    private final URI uri = URI.create("https://kurs-rublya.ru/api/v1/rates/USD/series/?limit=2");
    private final KursRublyaSource source = new KursRublyaSource(http, new KursRublyaMapper(mapper), mapper,
            Clock.systemUTC());

    @ParameterizedTest
    @CsvSource({"USD, https://kurs-rublya.ru/api/v1/rates/USD/series/?limit=2",
            "EUR, https://kurs-rublya.ru/api/v1/rates/EUR/series/?limit=2"})
    void requestRatesWithParams(String currency, String expected) {
        when(http.get(any(), anyMap())).thenReturn("{\"code\":\"" + currency + "\",\"count\":0,\"points\":[]}");

        assertTrue(source.fetch(Map.of("currency", currency, "limit", "2")).isEmpty());
        verify(http).get(eq(URI.create(expected)), anyMap());
    }

    @Test
    void failWithoutCurrency() {
        assertThrows(IllegalArgumentException.class, () -> source.fetch(Map.of("limit", "2")));
        verifyNoInteractions(http);
    }

    @Test
    void historyBecomesOneRecord() {
        when(http.get(eq(uri), anyMap())).thenReturn("""
                {"code":"USD","count":2,"points":[
                  {"dateIso":"2026-11-01","ratePerUnit":82.1234567890123456789},
                  {"dateIso":"2026-11-02","ratePerUnit":83.5}]}
                """);

        List<ApiRecord> records = source.fetch(Map.of("currency", "USD", "limit", "2"));

        assertEquals(1, records.size());
        assertEquals("Курс USD/RUB", records.getFirst().title());
        KursRublyaData data = mapper.treeToValue(records.getFirst().data(), KursRublyaData.class);
        assertEquals(2, data.points().size());
        assertEquals(new BigDecimal("82.1234567890123456789"), data.points().getFirst().ratePerUnit());
    }
}
