package org.halyavaradar.config;

import org.halyavaradar.core.storage.StorageFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class PollingPropertiesTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ApplicationConfig.class)
            .withPropertyValues("polling.max-concurrent-tasks=2", "polling.max-threads=10", "polling.interval-seconds=0",
                    "polling.format=csv", "polling.mode=append", "polling.file-path=data/test",
                    "polling.sources.freetogame[0].[sort-by]=popularity",
                    "polling.sources.freetogame[1].[sort-by]=popularity");

    @Test
    void readsProperties() {
        runner.run(context -> {
            PollingProperties properties = context.getBean(PollingProperties.class);
            assertEquals(0, properties.intervalSeconds());
            assertEquals(StorageFormat.CSV, properties.format());
            assertEquals(List.of(Map.of("sort-by", "popularity"), Map.of("sort-by", "popularity")),
                    properties.sources().get("freetogame"));
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"polling.max-concurrent-tasks=0", "polling.max-threads=0", "polling.interval-seconds=-1",
            "polling.format=xml"})
    void failsOnInvalidValue(String property) {
        runner.withPropertyValues(property).run(context -> assertNotNull(context.getStartupFailure()));
    }
}
