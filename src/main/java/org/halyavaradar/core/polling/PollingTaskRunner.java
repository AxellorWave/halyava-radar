package org.halyavaradar.core.polling;

import lombok.extern.slf4j.Slf4j;
import org.halyavaradar.core.http.ApiRequestException;
import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.service.StorageService;
import org.halyavaradar.core.source.SourceRegistry;
import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j(topic = "polling")
public class PollingTaskRunner {
    private final SourceRegistry sourceRegistry;
    private final StorageService storageService;
    private final Clock clock;

    public PollingTaskRunner(SourceRegistry sourceRegistry, StorageService storageService, Clock clock) {
        this.sourceRegistry = sourceRegistry;
        this.storageService = storageService;
        this.clock = clock;
    }

    public Instant run(PollingTask task) {
        String params = formatParams(task.params());
        log.info("[START] {} {}", task.source(), params);
        List<ApiRecord> records;
        try {
            records = sourceRegistry.getSource(task.source()).fetch(task.params());
        } catch (ApiRequestException | JacksonException | IllegalArgumentException | NullPointerException
                 | DateTimeException e) {
            if (Thread.currentThread().isInterrupted()) {
                log.info("[END] {} {} INTERRUPTED", task.source(), params);
            } else if (e.getCause() instanceof HttpTimeoutException) {
                log.warn("[END] {} {} TIMEOUT", task.source(), params);
            } else {
                log.warn("[END] {} {} ERROR {}", task.source(), params, e.getMessage(), e);
            }
            return clock.instant();
        }
        Instant finishedAt = clock.instant();
        log.info("[END] {} {} OK records={}", task.source(), params, records.size());
        try {
            storageService.write(records);
        } catch (IOException | JacksonException e) {
            log.error("Не удалось сохранить данные: источник={}, параметры={}", task.source(), params, e);
        }
        return finishedAt;
    }

    private String formatParams(Map<String, String> params) {
        return params.entrySet().stream()
                .map(param -> param.getKey() + "=" + param.getValue())
                .collect(Collectors.joining(" "));
    }
}
