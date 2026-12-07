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
    private final WriteMode mode;
    private boolean overwritten;

    public StorageService(FileStorage storage, WriteMode mode) {
        this.storage = storage;
        this.mode = mode;
    }

    public synchronized void write(List<ApiRecord> records) throws IOException {
        log.debug("Запись файла: хранилище={}, режим={}, перезапись выполнена={}, записей={}",
                storage.getClass().getSimpleName(), mode, overwritten, records.size());
        if (mode == WriteMode.OVERWRITE && !overwritten) {
            storage.save(records);
            overwritten = true;
        } else {
            storage.append(records);
        }
        log.debug("Запись файла завершена: записей={}", records.size());
    }

    public synchronized List<ApiRecord> read() throws IOException {
        log.debug("Чтение файла: хранилище={}", storage.getClass().getSimpleName());
        List<ApiRecord> records = storage.load();
        log.debug("Чтение файла завершено: записей={}", records.size());
        return records;
    }
}
