package org.halyavaradar.core.service;

import lombok.extern.slf4j.Slf4j;
import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.storage.FileStorage;
import org.halyavaradar.core.storage.WriteMode;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.locks.ReadWriteLock;

@Slf4j
public class StorageService {
    private final FileStorage storage;
    private final WriteMode mode;
    private final ReadWriteLock lock;
    private boolean overwritten;

    public StorageService(FileStorage storage, WriteMode mode, ReadWriteLock lock) {
        this.storage = storage;
        this.mode = mode;
        this.lock = lock;
    }

    public void write(List<ApiRecord> records) throws IOException {
        lock.writeLock().lock();
        try {
            log.debug("Запись файла: хранилище={}, режим={}, перезапись выполнена={}, записей={}",
                    storage.getClass().getSimpleName(), mode, overwritten, records.size());
            if (mode == WriteMode.OVERWRITE && !overwritten) {
                storage.save(records);
                overwritten = true;
            } else {
                storage.append(records);
            }
            log.debug("Запись файла завершена: записей={}", records.size());
        } finally {
            lock.writeLock().unlock();
        }
    }

    public List<ApiRecord> read() throws IOException {
        lock.readLock().lock();
        try {
            log.debug("Чтение файла: хранилище={}", storage.getClass().getSimpleName());
            List<ApiRecord> records = storage.load();
            log.debug("Чтение файла завершено: записей={}", records.size());
            return records;
        } finally {
            lock.readLock().unlock();
        }
    }
}
