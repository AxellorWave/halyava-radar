package org.halyavaradar.core.service;

import org.halyavaradar.core.storage.CsvFileStorage;
import org.halyavaradar.core.storage.FileStorage;
import org.halyavaradar.core.storage.JsonFileStorage;
import org.halyavaradar.core.storage.StorageFormat;
import org.halyavaradar.core.storage.WriteMode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;

public class StorageServiceFactory {
    private final JsonMapper jsonMapper;

    public StorageServiceFactory(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public StorageService createStorageService(Path filePath, StorageFormat format, WriteMode mode) {
        FileStorage storage = switch (format) {
            case JSON -> new JsonFileStorage(filePath, jsonMapper);
            case CSV -> new CsvFileStorage(filePath, jsonMapper);
        };

        return new StorageService(storage, mode);
    }
}
