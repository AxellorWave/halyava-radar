package org.halyavaradar;

import lombok.extern.slf4j.Slf4j;
import org.halyavaradar.cli.CommandLineFactory;
import org.halyavaradar.config.ApplicationFactory;
import org.halyavaradar.core.service.ApiAggregator;
import org.halyavaradar.core.source.SourceRegistry;
import picocli.CommandLine;

import java.io.UncheckedIOException;

@Slf4j
public class Main {
    public static void main(String[] args) {
        try (ApplicationFactory factory = new ApplicationFactory()) {
            SourceRegistry registry = factory.createSourceRegistry();
            ApiAggregator aggregator = factory.createAggregator(registry);
            new CommandLineFactory(aggregator, registry, factory,
                    factory.getJsonMapper()).create().execute(args);
        } catch (IllegalArgumentException | UncheckedIOException | CommandLine.InitializationException e) {
            log.error("Не удалось запустить или завершить приложение", e);
        }
    }
}
