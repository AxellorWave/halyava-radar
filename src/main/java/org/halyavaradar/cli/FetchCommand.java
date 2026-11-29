package org.halyavaradar.cli;

import lombok.extern.slf4j.Slf4j;
import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.service.ApiAggregator;
import org.halyavaradar.core.service.FetchResult;
import org.halyavaradar.core.service.StorageService;
import org.halyavaradar.core.service.StorageServiceFactory;
import org.halyavaradar.core.source.SourceRegistry;
import org.halyavaradar.core.storage.StorageFormat;
import org.halyavaradar.core.storage.WriteMode;
import picocli.CommandLine;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

@Slf4j
@CommandLine.Command(name = "fetch", description = "Получить данные из выбранных источников.",
        synopsisHeading = "Использование: ", optionListHeading = "%nПараметры:%n")
public class FetchCommand implements Runnable {
    private final ApiAggregator aggregator;
    private final SourceRegistry sourceRegistry;
    private final StorageServiceFactory storageServiceFactory;

    public FetchCommand(ApiAggregator aggregator, SourceRegistry sourceRegistry,
                        StorageServiceFactory storageServiceFactory) {
        this.aggregator = aggregator;
        this.sourceRegistry = sourceRegistry;
        this.storageServiceFactory = storageServiceFactory;
    }

    @CommandLine.Option(names = "--sources", split = ",",
            description = "Источники через запятую. По умолчанию — все.")
    @SuppressWarnings("unused")
    private Set<String> sources;

    @CommandLine.Option(names = "--format", defaultValue = "JSON",
            description = "Формат файла: ${COMPLETION-CANDIDATES}. По умолчанию: ${DEFAULT-VALUE}.")
    @SuppressWarnings("unused")
    private StorageFormat format;

    @CommandLine.Option(names = "--mode", defaultValue = "OVERWRITE",
            description = "Режим записи: ${COMPLETION-CANDIDATES}. По умолчанию: ${DEFAULT-VALUE}.")
    @SuppressWarnings("unused")
    private WriteMode mode;

    @CommandLine.Option(names = "--path", required = true, description = "Путь к файлу.")
    @SuppressWarnings("unused")
    private Path filePath;

    @CommandLine.Option(names = {"-h", "--help"}, usageHelp = true, description = "Показать справку.")
    @SuppressWarnings("unused")
    private boolean help;

    @CommandLine.Spec
    @SuppressWarnings("unused")
    private CommandLine.Model.CommandSpec spec;

    @Override
    public void run() {
        Set<String> availableSources = sourceRegistry.getSourceNames();
        Set<String> selectedSources = sources == null ? availableSources : sources;
        if (selectedSources.isEmpty()) {
            throw new CommandLine.ParameterException(spec.commandLine(), "Не выбран ни один источник.");
        }
        for (String source : selectedSources) {
            if (!availableSources.contains(source)) {
                throw new CommandLine.ParameterException(spec.commandLine(), "Неизвестный источник: " + source
                        + ". Доступные: " + String.join(", ", availableSources));
            }
        }

        log.info("Запуск получения данных: источники={}, формат={}, режим={}, файл={}",
                selectedSources, format, mode, filePath);
        FetchResult result = aggregator.fetch(selectedSources);
        if (result.successfulSourceCount() == 0) {
            log.error("Не удалось получить данные ни из одного источника. Файл не изменён. Источники с ошибками: {}",
                    String.join(", ", result.failedSources()));
            return;
        }
        List<ApiRecord> records = result.records();
        if (records.isEmpty()) {
            log.warn("Источники не вернули записей: файл={}, режим записи={}", filePath, mode);
        }
        StorageService storageService = storageServiceFactory.createStorageService(filePath, format);
        try {
            storageService.write(records, mode);
        } catch (IOException e) {
            throw new UncheckedIOException("Не удалось сохранить файл: " + filePath, e);
        }

        log.info("Сохранено записей: {}, формат: {}, режим: {}, файл: {}",
                records.size(), format, mode, filePath);

        if (!result.failedSources().isEmpty()) {
            log.warn("Данные сохранены частично. Источники с ошибками: {}",
                    String.join(", ", result.failedSources()));
        }
    }
}
