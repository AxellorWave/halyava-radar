package org.halyavaradar.core.polling;

import org.halyavaradar.config.JsonMapperFactory;
import org.halyavaradar.config.PollingProperties;
import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.service.StorageServiceFactory;
import org.halyavaradar.core.source.ApiSource;
import org.halyavaradar.core.source.SourceRegistry;
import org.halyavaradar.core.storage.StorageFormat;
import org.halyavaradar.core.storage.WriteMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class PollingServiceTest {
    private static final PollingRequest EMPTY_REQUEST = new PollingRequest(null, null, null, null, null, null, null);

    @TempDir
    static Path dir;

    private final ApiSource games = mock(ApiSource.class);
    private final ApiSource rates = mock(ApiSource.class);
    private final PollingScheduler scheduler = mock(PollingScheduler.class);
    private final PollingService service;

    PollingServiceTest() {
        when(games.getName()).thenReturn("games");
        when(rates.getName()).thenReturn("rates");
        Map<String, List<Map<String, String>>> sources = new LinkedHashMap<>();
        sources.put("games", List.of(Map.of("id", "1"), Map.of("id", "2")));
        sources.put("rates", List.of(Map.of("currency", "USD")));
        PollingProperties properties = new PollingProperties(3, 10, 10, StorageFormat.JSON, WriteMode.OVERWRITE,
                dir.resolve("records"), sources);
        service = new PollingService(properties, new SourceRegistry(List.of(games, rates)),
                new StorageServiceFactory(JsonMapperFactory.create()), scheduler, Clock.systemUTC());
    }

    @Test
    void startUsesConfigDefaults() {
        service.start(EMPTY_REQUEST);

        verify(scheduler).start(eq(List.of(new PollingTask("games", Map.of("id", "1")),
                new PollingTask("games", Map.of("id", "2")), new PollingTask("rates", Map.of("currency", "USD")))),
                eq(3), eq(Duration.ofSeconds(10)), any());
    }

    @Test
    void requestOverridesConfig() {
        service.start(new PollingRequest(List.of("rates"), 1, 5, null, null, null,
                Map.of("rates", List.of(Map.of("currency", "EUR"), Map.of("currency", "CNY")))));

        verify(scheduler).start(eq(List.of(new PollingTask("rates", Map.of("currency", "EUR")),
                new PollingTask("rates", Map.of("currency", "CNY")))), eq(1), eq(Duration.ofSeconds(5)), any());
    }

    @ParameterizedTest
    @CsvSource({"10, 1", "0, 2"})
    void duplicatesCollapseOnlyWhenIntervalIsNotZero(int t, int expectedTasks) {
        Map<String, String> usd = Map.of("currency", "USD");
        service.start(new PollingRequest(List.of("rates"), null, t, null, null, null,
                Map.of("rates", List.of(usd, usd))));

        verify(scheduler).start(eq(Collections.nCopies(expectedTasks, new PollingTask("rates", usd))), eq(3),
                eq(Duration.ofSeconds(t)), any());
    }

    @ParameterizedTest
    @CsvSource({", , records.json", "games, , games.json", "rates, CSV, rates.csv", "deals.csv, , deals.csv",
            "news.JSON, JSON, news.json"})
    void fileNameDefinesFile(String fileName, StorageFormat format, String expectedFile) {
        service.start(new PollingRequest(List.of("games"), null, null, format, null, fileName, null));
        ArgumentCaptor<PollingTaskRunner> runner = ArgumentCaptor.forClass(PollingTaskRunner.class);
        verify(scheduler).start(any(), anyInt(), any(), runner.capture());

        runner.getValue().run(new PollingTask("games", Map.of()));

        assertTrue(Files.exists(dir.resolve(expectedFile)));
    }

    static Stream<PollingRequest> invalidRequests() {
        return Stream.of(
                new PollingRequest(List.of("weather"), null, null, null, null, null, null),
                new PollingRequest(List.of(), null, null, null, null, null, null),
                new PollingRequest(null, null, null, null, null, null, Map.of("rates", List.of())),
                new PollingRequest(null, null, null, null, null, null,
                        Map.of("rates", Collections.singletonList(null))),
                new PollingRequest(List.of("games"), null, null, null, null, null,
                        Map.of("rates", List.of(Map.of("currency", "EUR")))),
                new PollingRequest(null, 0, null, null, null, null, null),
                new PollingRequest(null, 11, null, null, null, null, null),
                new PollingRequest(null, null, -1, null, null, null, null),
                new PollingRequest(null, null, null, null, null, "../records", null),
                new PollingRequest(null, null, null, null, null, "records.txt", null),
                new PollingRequest(null, null, null, StorageFormat.JSON, null, "records.csv", null));
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void invalidRequestFails(PollingRequest request) {
        assertThrows(InvalidPollingRequestException.class, () -> service.start(request));
        verifyNoInteractions(scheduler);
    }

    @Test
    void secondStartFails() {
        assertThrows(InvalidPollingRequestException.class,
                () -> service.start(new PollingRequest(null, 0, null, null, null, null, null)));
        service.start(EMPTY_REQUEST);

        assertThrows(PollingAlreadyRunningException.class, () -> service.start(EMPTY_REQUEST));
        verify(scheduler).start(any(), anyInt(), any(), any());
    }

    @Test
    void stopAllowsNewStart() {
        service.start(new PollingRequest(List.of("rates"), 2, 0, null, null, null, null));
        assertEquals(new PollingStatus(true, List.of(new PollingTask("rates", Map.of("currency", "USD"))), 2, 0),
                service.status());

        service.stop();
        service.stop();
        assertEquals(new PollingStatus(false, List.of(), 3, 10), service.status());
        service.start(EMPTY_REQUEST);

        verify(scheduler).stop();
        verify(scheduler, times(2)).start(any(), anyInt(), any(), any());
    }

    @Test
    void readDataFiltersBySource() throws Exception {
        JsonMapper mapper = JsonMapperFactory.create();
        ApiRecord game = new ApiRecord("games", "Game", "https://example.com", Instant.EPOCH, mapper.readTree("{}"));
        ApiRecord rate = new ApiRecord("rates", "USD", "https://example.com", Instant.EPOCH, mapper.readTree("{}"));
        new StorageServiceFactory(mapper).createStorageService(dir.resolve("records.json"), StorageFormat.JSON,
                WriteMode.OVERWRITE).write(List.of(game, rate));

        assertEquals(List.of(game, rate), service.readData(null));
        assertEquals(List.of(rate), service.readData("rates"));
        assertThrows(InvalidPollingRequestException.class, () -> service.readData("weather"));
    }
}
