package org.halyavaradar.core.service;

import lombok.extern.slf4j.Slf4j;
import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.storage.FileStorage;
import org.halyavaradar.core.storage.WriteMode;

import java.io.IOException;
import java.util.List;

@Slf4j
public class StorageService {
    private final FileStorage storage;

    public StorageService(FileStorage storage) {
        this.storage = storage;
    }

    public void write(List<ApiRecord> records, WriteMode mode) throws IOException {
        log.debug("Запись файла: хранилище={}, режим={}, записей={}",
                storage.getClass().getSimpleName(), mode, records.size());
        switch (mode) {
            case OVERWRITE -> storage.save(records);
            case APPEND -> storage.append(records);
        }
        log.debug("Запись файла завершена: записей={}", records.size());
    }

    public List<ApiRecord> read() throws IOException {
        log.debug("Чтение файла: хранилище={}", storage.getClass().getSimpleName());
        List<ApiRecord> records = storage.load();
        log.debug("Чтение файла завершено: записей={}", records.size());
        return records;
    }
}
