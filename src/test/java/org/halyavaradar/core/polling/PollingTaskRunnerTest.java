package org.halyavaradar.core.polling;

import org.halyavaradar.config.JsonMapperFactory;
import org.halyavaradar.core.http.ApiRequestException;
import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.service.StorageService;
import org.halyavaradar.core.source.ApiSource;
import org.halyavaradar.core.source.SourceRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.core.exc.StreamReadException;

import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class PollingTaskRunnerTest {
    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final PollingTask TASK = new PollingTask("test", Map.of("category", "shooter"));

    private final ApiSource source = mock(ApiSource.class);
    private final StorageService storageService = mock(StorageService.class);
    private final PollingTaskRunner runner;

    PollingTaskRunnerTest() {
        when(source.getName()).thenReturn("test");
        runner = new PollingTaskRunner(new SourceRegistry(List.of(source)), storageService,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void successWritesRecords() throws Exception {
        List<ApiRecord> records = List.of(new ApiRecord("test", "Game", "https://example.com", Instant.EPOCH,
                JsonMapperFactory.create().readTree("{}")));
        when(source.fetch(TASK.params())).thenReturn(records);

        assertEquals(NOW, runner.run(TASK));
        verify(storageService).write(records);
    }

    @Test
    void emptyResultIsWritten() throws Exception {
        when(source.fetch(TASK.params())).thenReturn(List.of());

        assertEquals(NOW, runner.run(TASK));
        verify(storageService).write(List.of());
    }

    static Stream<RuntimeException> fetchErrors() {
        return Stream.of(
                new ApiRequestException("HTTP request failed", new HttpTimeoutException("Request timed out")),
                new ApiRequestException("Unexpected HTTP status: 500", null),
                new StreamReadException("Unexpected end of input"),
                new IllegalArgumentException("Parameter currency is required"),
                new NullPointerException("Field salePrice is missing"),
                new DateTimeException("Invalid date"));
    }

    @ParameterizedTest
    @MethodSource("fetchErrors")
    void fetchErrorSkipsWrite(RuntimeException error) {
        when(source.fetch(TASK.params())).thenThrow(error);

        assertEquals(NOW, runner.run(TASK));
        verifyNoInteractions(storageService);
    }

    static Stream<Exception> writeErrors() {
        return Stream.of(new IOException("Disk full"), new StreamReadException("Unexpected end of input"));
    }

    @ParameterizedTest
    @MethodSource("writeErrors")
    void writeErrorDoesNotThrow(Exception error) throws Exception {
        when(source.fetch(TASK.params())).thenReturn(List.of());
        doThrow(error).when(storageService).write(List.of());

        assertEquals(NOW, runner.run(TASK));
    }

    @Test
    void interruptKeepsFlag() {
        when(source.fetch(TASK.params())).thenAnswer(invocation -> {
            Thread.currentThread().interrupt();
            throw new ApiRequestException("HTTP request interrupted", new InterruptedException());
        });

        assertEquals(NOW, runner.run(TASK));
        assertTrue(Thread.interrupted());
        verifyNoInteractions(storageService);
    }
}
