package org.halyavaradar.core.source.kursrublya;

import org.halyavaradar.config.JsonMapperFactory;
import org.halyavaradar.core.http.ApiHttpClient;
import org.halyavaradar.core.model.ApiRecord;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class KursRublyaSourceTest {
    private final ApiHttpClient http = mock(ApiHttpClient.class);
    private final JsonMapper mapper = JsonMapperFactory.create();
    private final URI uri = URI.create("https://example.com/rates");
    private final KursRublyaSource source = new KursRublyaSource(http, new KursRublyaMapper(mapper), mapper,
            uri, Clock.systemUTC());

    @Test
    void historyBecomesOneRecord() {
        when(http.get(eq(uri), anyMap())).thenReturn("""
                {"code":"USD","count":2,"points":[
                  {"dateIso":"2026-11-01","ratePerUnit":82.1234567890123456789},
                  {"dateIso":"2026-11-02","ratePerUnit":83.5}]}
                """);

        List<ApiRecord> records = source.fetch();

        assertEquals(1, records.size());
        assertEquals("Курс USD/RUB", records.getFirst().title());
        KursRublyaData data = mapper.treeToValue(records.getFirst().data(), KursRublyaData.class);
        assertEquals(2, data.points().size());
        assertEquals(new BigDecimal("82.1234567890123456789"), data.points().getFirst().ratePerUnit());
    }

    @Test
    void emptyHistoryReturnsNoRecords() {
        when(http.get(eq(uri), anyMap())).thenReturn("{\"code\":\"USD\",\"count\":0,\"points\":[]}");
        assertTrue(source.fetch().isEmpty());
    }
}
