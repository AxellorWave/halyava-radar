package org.halyavaradar.cli;

import org.halyavaradar.config.ApplicationFactory;
import org.halyavaradar.core.http.ApiRequestException;
import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.service.ApiAggregator;
import org.halyavaradar.core.source.ApiSource;
import org.halyavaradar.core.source.SourceRegistry;
import org.halyavaradar.core.storage.StorageFormat;
import org.halyavaradar.core.storage.WriteMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CliTest {
    @TempDir
    Path dir;
    private ApplicationFactory factory;
    private ApiSource first;
    private ApiSource second;
    private CommandLine cli;
    private final StringWriter output = new StringWriter();

    @BeforeEach
    void setUp() {
        factory = new ApplicationFactory();
        first = source("first");
        second = source("second");
        when(first.fetch()).thenReturn(List.of(record("first")));
        when(second.fetch()).thenReturn(List.of(record("second")));
        SourceRegistry registry = new SourceRegistry(List.of(first, second));
        cli = new CommandLineFactory(new ApiAggregator(registry), registry, factory, factory.getJsonMapper()).create();
        cli.setOut(new PrintWriter(output));
        cli.setErr(new PrintWriter(new StringWriter()));
    }

    @AfterEach
    void closeFactory() {
        factory.close();
    }

    @Test
    void fetchAndReadJson() throws Exception {
        Path file = dir.resolve("data.json");
        assertEquals(0, cli.execute("fetch", "--path", file.toString()));
        assertEquals(2, factory.createStorageService(file, StorageFormat.JSON).read().size());

        assertEquals(0, cli.execute("read", "--path", file.toString(), "--source", "first"));
        var json = factory.getJsonMapper().readTree(output.toString());
        assertEquals(1, json.size());
        assertEquals("first", json.get(0).get("source").asString());
    }

    @Test
    void appendCsvWithoutFetchingDuplicateSources() throws Exception {
        Path file = dir.resolve("data.csv");
        var storage = factory.createStorageService(file, StorageFormat.CSV);
        storage.write(List.of(record("second")), WriteMode.OVERWRITE);

        assertEquals(0, cli.execute("fetch", "--sources", "first,first", "--format", "csv",
                "--mode", "append", "--path", file.toString()));

        assertEquals(List.of(record("second"), record("first")), storage.read());
        verify(first).fetch();
        verify(second, never()).fetch();
    }

    @Test
    void rejectUnknownSource() {
        Path file = dir.resolve("data.json");
        assertEquals(2, cli.execute("fetch", "--sources", "unknown", "--path", file.toString()));
        assertFalse(Files.exists(file));
        verify(first, never()).fetch();
        verify(second, never()).fetch();
    }

    @Test
    void rejectEmptySourceSelection() {
        Path file = dir.resolve("data.json");
        assertEquals(2, cli.execute("fetch", "--sources", ",", "--path", file.toString()));
        assertFalse(Files.exists(file));
        verify(first, never()).fetch();
    }

    @Test
    void keepFileWhenAllSourcesFail() throws Exception {
        Path file = dir.resolve("data.json");
        String original = factory.getJsonMapper().writeValueAsString(List.of(record("first")));
        Files.writeString(file, original);
        when(first.fetch()).thenThrow(new ApiRequestException("Offline", null));
        when(second.fetch()).thenThrow(new ApiRequestException("Offline", null));

        cli.execute("fetch", "--path", file.toString());

        assertEquals(original, Files.readString(file));
    }

    @Test
    void saveRecordsFromWorkingSource() throws Exception {
        Path file = dir.resolve("data.json");
        when(second.fetch()).thenThrow(new ApiRequestException("Offline", null));

        cli.execute("fetch", "--path", file.toString());

        assertEquals(List.of(record("first")), factory.createStorageService(file, StorageFormat.JSON).read());
    }

    @Test
    void overwriteWithSuccessfulEmptyResult() throws Exception {
        Path file = dir.resolve("data.json");
        var storage = factory.createStorageService(file, StorageFormat.JSON);
        storage.write(List.of(record("first")), WriteMode.OVERWRITE);
        when(first.fetch()).thenReturn(List.of());
        when(second.fetch()).thenReturn(List.of());

        cli.execute("fetch", "--path", file.toString());

        assertTrue(storage.read().isEmpty());
    }

    @Test
    void interruptionSkipsOtherSourcesAndSaving() throws Exception {
        Path file = dir.resolve("data.json");
        String original = factory.getJsonMapper().writeValueAsString(List.of(record("first")));
        Files.writeString(file, original);
        when(first.fetch()).thenAnswer(call -> {
            Thread.currentThread().interrupt();
            throw new ApiRequestException("Interrupted", new InterruptedException());
        });

        try {
            assertEquals(1, cli.execute("fetch", "--path", file.toString()));
            assertTrue(Thread.currentThread().isInterrupted());
            verify(second, never()).fetch();
        } finally {
            Thread.interrupted();
        }
        assertEquals(original, Files.readString(file));
    }

    @Test
    void handleReadError() {
        assertEquals(1, cli.execute("read", "--path", dir.toString()));
        assertTrue(output.toString().isEmpty());
    }

    @Test
    void requireOutputPath() {
        assertEquals(2, cli.execute("fetch"));
        verify(first, never()).fetch();
    }

    @Test
    void showHelpWithoutRunningSources() {
        assertEquals(0, cli.execute("fetch", "--help"));
        assertTrue(output.toString().contains("--sources"));
        verify(first, never()).fetch();
    }

    private ApiSource source(String name) {
        ApiSource source = mock(ApiSource.class);
        when(source.getName()).thenReturn(name);
        return source;
    }

    private ApiRecord record(String source) {
        return new ApiRecord(source, "Game", "https://example.com", Instant.EPOCH,
                factory.getJsonMapper().readTree("{}"));
    }
}
