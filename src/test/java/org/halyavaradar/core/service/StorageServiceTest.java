package org.halyavaradar.core.service;

import org.halyavaradar.config.JsonMapperFactory;
import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.storage.FileStorage;
import org.halyavaradar.core.storage.StorageFormat;
import org.halyavaradar.core.storage.WriteMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class StorageServiceTest {
    @TempDir
    Path dir;
    private final JsonMapper mapper = JsonMapperFactory.create();
    private final StorageServiceFactory factory = new StorageServiceFactory(mapper);

    @ParameterizedTest
    @EnumSource(StorageFormat.class)
    void overwriteReplacesOnlyOnFirstWrite(StorageFormat format) throws Exception {
        Path file = dir.resolve("records");
        factory.createStorageService(file, format, WriteMode.APPEND).write(List.of(record("Old")));
        StorageService service = factory.createStorageService(file, format, WriteMode.OVERWRITE);

        service.write(List.of(record("A")));
        service.write(List.of(record("B")));

        assertEquals(List.of(record("A"), record("B")), service.read());
    }

    @ParameterizedTest
    @EnumSource(StorageFormat.class)
    void concurrentWritesKeepAllRecords(StorageFormat format) throws Exception {
        StorageService service = factory.createStorageService(dir.resolve("records"), format, WriteMode.APPEND);
        try (ExecutorService executor = Executors.newFixedThreadPool(20)) {
            for (int i = 0; i < 20; i++) {
                ApiRecord record = record("Record " + i);
                executor.submit(() -> {
                    service.write(List.of(record));
                    return null;
                });
            }
        }

        assertEquals(20, service.read().size());
    }

    @Test
    void failedOverwriteIsRetried() throws Exception {
        FileStorage storage = mock(FileStorage.class);
        List<ApiRecord> records = List.of(record("A"));
        doThrow(new IOException("Disk full")).doNothing().when(storage).save(records);
        StorageService service = new StorageService(storage, WriteMode.OVERWRITE);

        assertThrows(IOException.class, () -> service.write(records));
        service.write(records);

        verify(storage, times(2)).save(records);
        verify(storage, never()).append(any());
    }

    private ApiRecord record(String title) {
        return new ApiRecord("test", title, "https://example.com", Instant.EPOCH, mapper.readTree("{}"));
    }
}
