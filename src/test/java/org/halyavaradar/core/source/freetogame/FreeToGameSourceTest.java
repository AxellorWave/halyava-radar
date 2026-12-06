package org.halyavaradar.core.source.freetogame;

import org.halyavaradar.config.JsonMapperFactory;
import org.halyavaradar.core.http.ApiHttpClient;
import org.halyavaradar.core.model.ApiRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FreeToGameSourceTest {
    private final ApiHttpClient http = mock(ApiHttpClient.class);
    private final JsonMapper mapper = JsonMapperFactory.create();
    private final URI games = URI.create("https://www.freetogame.com/api/games?category=shooter");
    private final FreeToGameSource source = new FreeToGameSource(http, new FreeToGameMapper(mapper), mapper,
            1, Clock.systemUTC());

    @ParameterizedTest
    @CsvSource({"shooter, https://www.freetogame.com/api/games?category=shooter",
            "mmorpg, https://www.freetogame.com/api/games?category=mmorpg"})
    void requestGamesWithParams(String category, String expected) {
        when(http.get(any(), anyMap())).thenReturn("[]");

        assertTrue(source.fetch(Map.of("category", category)).isEmpty());
        verify(http).get(eq(URI.create(expected)), anyMap());
        verifyNoMoreInteractions(http);
    }

    @Test
    void keepApiOrderAndRespectLimit() {
        when(http.get(eq(games), anyMap())).thenReturn("[{\"id\":2},{\"id\":1}]");
        URI detail = URI.create("https://www.freetogame.com/api/game?id=2");
        when(http.get(eq(detail), anyMap())).thenReturn("{\"id\":2,\"title\":\"Game\"}");

        List<ApiRecord> records = source.fetch(Map.of("category", "shooter"));

        assertEquals(1, records.size());
        assertEquals(2, records.getFirst().data().get("gameId").asInt());
        assertEquals("FREE_TO_PLAY", records.getFirst().data().get("type").asString());
        verify(http, never()).get(eq(URI.create("https://www.freetogame.com/api/game?id=1")), anyMap());
    }
}
