package org.halyavaradar;

import org.halyavaradar.config.PollingProperties;
import org.halyavaradar.core.source.SourceRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class MainTest {
    @Autowired
    private SourceRegistry sourceRegistry;

    @Autowired
    private PollingProperties pollingProperties;

    @Test
    void contextContainsAllSources() {
        assertEquals(Set.of("cheapshark", "freetogame", "kursrublya"), sourceRegistry.getSourceNames());
    }

    @Test
    void configContainsAllSources() {
        assertEquals(sourceRegistry.getSourceNames(), pollingProperties.sources().keySet());
    }
}
