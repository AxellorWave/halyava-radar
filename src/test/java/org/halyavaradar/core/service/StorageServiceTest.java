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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.ReentrantReadWriteLock;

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
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(20)) {
            for (int i = 0; i < 20; i++) {
                ApiRecord record = record("Record " + i);
                futures.add(executor.submit(() -> {
                    start.await();
                    service.write(List.of(record));
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        }

        assertEquals(20, service.read().size());
    }

    @Test
    void failedOverwriteIsRetried() throws Exception {
        FileStorage storage = mock(FileStorage.class);
        List<ApiRecord> records = List.of(record("A"));
        doThrow(new IOException("Disk full")).doNothing().when(storage).save(records);
        StorageService service = new StorageService(storage, WriteMode.OVERWRITE, new ReentrantReadWriteLock());

        assertThrows(IOException.class, () -> service.write(records));
        service.write(records);

        verify(storage, times(2)).save(records);
        verify(storage, never()).append(any());
    }

    @Test
    void readWaitsForWrite() throws Exception {
        FileStorage storage = mock(FileStorage.class);
        CountDownLatch saveStarted = new CountDownLatch(1);
        CountDownLatch finishSave = new CountDownLatch(1);
        doAnswer(invocation -> {
            saveStarted.countDown();
            finishSave.await();
            return null;
        }).when(storage).save(any());
        when(storage.load()).thenReturn(List.of());
        StorageService service = new StorageService(storage, WriteMode.OVERWRITE, new ReentrantReadWriteLock());

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> write = executor.submit(() -> {
                service.write(List.of());
                return null;
            });
            saveStarted.await();
            Future<List<ApiRecord>> read = executor.submit(service::read);

            try {
                assertThrows(TimeoutException.class, () -> read.get(200, TimeUnit.MILLISECONDS));
            } finally {
                finishSave.countDown();
            }
            write.get();
            assertEquals(List.of(), read.get());
        }
    }

    private ApiRecord record(String title) {
        return new ApiRecord("test", title, "https://example.com", Instant.EPOCH, mapper.readTree("{}"));
    }
}
