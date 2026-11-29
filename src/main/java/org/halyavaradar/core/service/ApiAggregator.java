package org.halyavaradar.core.service;

import lombok.extern.slf4j.Slf4j;
import org.halyavaradar.core.http.ApiRequestException;
import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.source.ApiSource;
import org.halyavaradar.core.source.SourceRegistry;
import tools.jackson.core.JacksonException;

import java.time.DateTimeException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Slf4j
public class ApiAggregator {
    private final SourceRegistry sourceRegistry;

    public ApiAggregator(SourceRegistry sourceRegistry) {
        this.sourceRegistry = sourceRegistry;
    }

    public FetchResult fetch(Collection<String> sourceNames) {
        List<ApiRecord> records = new ArrayList<>();
        int successfulSourceCount = 0;
        List<String> failedSources = new ArrayList<>();
        log.info("Начат сбор данных: источников={}", sourceNames.size());
        for (String sourceName : sourceNames) {
            ApiSource source = sourceRegistry.getSource(sourceName);
            try {
                records.addAll(source.fetch());
                successfulSourceCount++;
            } catch (ApiRequestException | JacksonException | IllegalArgumentException
                     | NullPointerException | DateTimeException | ArithmeticException e) {
                if (Thread.currentThread().isInterrupted()) {
                    throw e;
                }
                failedSources.add(sourceName);
                log.warn("Не удалось получить данные источника {}. Сбор остальных источников продолжается",
                        sourceName, e);
            }
        }
        log.info("Сбор данных завершён: записей={}, источников с ошибкой={}", records.size(), failedSources.size());
        return new FetchResult(records, successfulSourceCount, failedSources);
    }
}
