package org.halyavaradar.core.storage;

import org.halyavaradar.config.JsonMapperFactory;
import org.halyavaradar.core.model.ApiRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class FileStorageTest {
    @TempDir
    Path dir;
    private final JsonMapper mapper = JsonMapperFactory.create();

    @ParameterizedTest
    @EnumSource(StorageFormat.class)
    void saveAndLoad(StorageFormat format) throws Exception {
        FileStorage storage = storage(format);
        ApiRecord record = record("Игра, \"Deluxe\"\nОписание");

        storage.save(List.of(record));

        assertEquals(List.of(record), storage.load());
    }

    @ParameterizedTest
    @EnumSource(StorageFormat.class)
    void appendKeepsExistingRecords(StorageFormat format) throws Exception {
        FileStorage storage = storage(format);
        ApiRecord first = record("First");
        ApiRecord second = record("Second");
        storage.save(List.of(first));

        storage.append(List.of(second));

        assertEquals(List.of(first, second), storage.load());
    }

    @ParameterizedTest
    @EnumSource(StorageFormat.class)
    void overwriteCanClearRecords(StorageFormat format) throws Exception {
        FileStorage storage = storage(format);
        storage.save(List.of(record("Old")));

        storage.save(List.of());

        assertTrue(storage.load().isEmpty());
    }

    @ParameterizedTest
    @EnumSource(StorageFormat.class)
    void appendDoesNotOverwriteBrokenFile(StorageFormat format) throws Exception {
        Path file = dir.resolve("data/records");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "broken");
        FileStorage storage = storage(format);

        if (format == StorageFormat.JSON) {
            assertThrows(JacksonException.class, () -> storage.append(List.of(record("New"))));
            assertThrows(JacksonException.class, () -> storage.append(List.of()));
        } else {
            assertThrows(IOException.class, () -> storage.append(List.of(record("New"))));
        }
        assertEquals("broken", Files.readString(file));
    }

    @Test
    void emptyJsonAppendKeepsOriginalFile() throws Exception {
        Path file = dir.resolve("records.json");
        String original = mapper.writeValueAsString(List.of(record("Old")));
        Files.writeString(file, original);

        new JsonFileStorage(file, mapper).append(List.of());

        assertEquals(original, Files.readString(file));
    }

    @Test
    void emptyJsonAppendCreatesMissingFile() throws Exception {
        Path file = dir.resolve("records.json");
        JsonFileStorage storage = new JsonFileStorage(file, mapper);

        storage.append(List.of());

        assertTrue(Files.exists(file));
        assertTrue(storage.load().isEmpty());
    }

    @ParameterizedTest
    @EnumSource(StorageFormat.class)
    void missingFileIsEmpty(StorageFormat format) throws Exception {
        assertTrue(storage(format).load().isEmpty());
    }

    static Stream<Arguments> brokenCsv() {
        return Stream.of(
                Arguments.of("\"name\",\"price\"\n", IOException.class),
                Arguments.of("\"source\",\"title\",\"url\",\"fetchedAt\",\"data\"\n\"test\",\"Game\"\n",
                        IllegalArgumentException.class));
    }

    @ParameterizedTest
    @MethodSource("brokenCsv")
    void brokenCsvFailsOnLoad(String content, Class<? extends Exception> error) throws Exception {
        Path file = dir.resolve("records.csv");
        Files.writeString(file, content);

        assertThrows(error, () -> new CsvFileStorage(file, mapper).load());
    }

    private FileStorage storage(StorageFormat format) {
        Path file = dir.resolve("data/records");
        return switch (format) {
            case JSON -> new JsonFileStorage(file, mapper);
            case CSV -> new CsvFileStorage(file, mapper);
        };
    }

    private ApiRecord record(String title) {
        return new ApiRecord("test", title, "https://example.com", Instant.EPOCH,
                mapper.readTree("{\"price\":1.234567890123456789}"));
    }
}
