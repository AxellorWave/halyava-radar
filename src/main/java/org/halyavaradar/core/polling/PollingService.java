package org.halyavaradar.core.polling;

import org.halyavaradar.config.PollingProperties;
import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.service.StorageService;
import org.halyavaradar.core.service.StorageServiceFactory;
import org.halyavaradar.core.source.SourceRegistry;
import org.halyavaradar.core.storage.StorageFormat;
import org.halyavaradar.core.storage.WriteMode;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PollingService {
    private static final Pattern FILE_NAME = Pattern.compile("([\\w-]+)(?:\\.(\\w+))?");

    private final PollingProperties properties;
    private final SourceRegistry sourceRegistry;
    private final StorageServiceFactory storageServiceFactory;
    private final PollingScheduler scheduler;
    private final Clock clock;
    private boolean running;
    private List<PollingTask> tasks;
    private int n;
    private int t;
    private StorageService storageService;

    public PollingService(PollingProperties properties, SourceRegistry sourceRegistry,
                          StorageServiceFactory storageServiceFactory, PollingScheduler scheduler, Clock clock) {
        this.properties = properties;
        this.sourceRegistry = sourceRegistry;
        this.storageServiceFactory = storageServiceFactory;
        this.scheduler = scheduler;
        this.clock = clock;
        storageService = storageServiceFactory.createStorageService(
                filePath(properties.filePath().getFileName().toString(), properties.format()), properties.format(),
                properties.mode());
    }

    public synchronized void start(PollingRequest request) {
        if (running) {
            throw new PollingAlreadyRunningException("Polling is already running");
        }
        int n = request.n() == null ? properties.maxConcurrentTasks() : request.n();
        int t = request.t() == null ? properties.intervalSeconds() : request.t();
        if (n < 1) {
            throw new InvalidPollingRequestException("Parameter n must be at least 1");
        }
        if (n > properties.maxThreads()) {
            throw new InvalidPollingRequestException("Parameter n must not exceed " + properties.maxThreads());
        }
        if (t < 0) {
            throw new InvalidPollingRequestException("Parameter t must not be negative");
        }
        StorageFormat format = request.format() == null ? properties.format() : request.format();
        String name = properties.filePath().getFileName().toString();
        if (request.fileName() != null) {
            Matcher matcher = FILE_NAME.matcher(request.fileName());
            if (!matcher.matches()) {
                throw new InvalidPollingRequestException("File name must contain only letters, digits, _ and -");
            }
            name = matcher.group(1);
            if (matcher.group(2) != null) {
                StorageFormat extensionFormat = formatByExtension(matcher.group(2));
                if (request.format() != null && request.format() != extensionFormat) {
                    throw new InvalidPollingRequestException("File extension does not match format");
                }
                format = extensionFormat;
            }
        }
        WriteMode mode = request.mode() == null ? properties.mode() : request.mode();
        List<PollingTask> tasks = prepareTasks(request, t);
        storageService = storageServiceFactory.createStorageService(filePath(name, format), format, mode);
        scheduler.start(tasks, n, Duration.ofSeconds(t), new PollingTaskRunner(sourceRegistry, storageService, clock));
        this.tasks = tasks;
        this.n = n;
        this.t = t;
        running = true;
    }

    public synchronized void stop() {
        if (!running) {
            return;
        }
        scheduler.stop();
        running = false;
    }

    public synchronized List<ApiRecord> readData(String source) throws IOException {
        if (source != null && !sourceRegistry.getSourceNames().contains(source)) {
            throw new InvalidPollingRequestException("Source " + source + " does not exist");
        }
        List<ApiRecord> records = storageService.read();
        return source == null ? records : records.stream().filter(record -> record.source().equals(source)).toList();
    }

    public synchronized PollingStatus status() {
        if (running) {
            return new PollingStatus(true, tasks, n, t);
        }
        return new PollingStatus(false, List.of(), properties.maxConcurrentTasks(), properties.intervalSeconds());
    }

    private Path filePath(String name, StorageFormat format) {
        return properties.filePath().resolveSibling(name + "." + format.name().toLowerCase());
    }

    private StorageFormat formatByExtension(String extension) {
        try {
            return StorageFormat.valueOf(extension.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new InvalidPollingRequestException("Unsupported file extension " + extension);
        }
    }

    private List<PollingTask> prepareTasks(PollingRequest request, int t) {
        List<String> apis = request.apis() == null ? List.copyOf(properties.sources().keySet()) : request.apis();
        Map<String, List<Map<String, String>>> sources = request.sources() == null ? Map.of() : request.sources();
        if (apis.isEmpty()) {
            throw new InvalidPollingRequestException("Sources are not specified");
        }
        for (String api : sources.keySet()) {
            if (!apis.contains(api)) {
                throw new InvalidPollingRequestException("Source " + api + " is not in apis");
            }
        }
        List<PollingTask> tasks = new ArrayList<>();
        for (String api : apis) {
            if (!sourceRegistry.getSourceNames().contains(api)) {
                throw new InvalidPollingRequestException("Source " + api + " does not exist");
            }
            List<Map<String, String>> paramSets = sources.getOrDefault(api, properties.sources().get(api));
            if (paramSets == null || paramSets.isEmpty()) {
                throw new InvalidPollingRequestException("Source " + api + " has no parameter sets");
            }
            for (Map<String, String> params : paramSets) {
                if (params == null) {
                    throw new InvalidPollingRequestException("Source " + api + " has empty parameter set");
                }
                tasks.add(new PollingTask(api, params));
            }
        }
        return t == 0 ? tasks : tasks.stream().distinct().toList();
    }
}
