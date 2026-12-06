package org.halyavaradar;

import org.halyavaradar.config.PollingProperties;
import org.halyavaradar.core.source.SourceRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;

import java.net.http.HttpClient;
import java.util.Set;
import java.util.concurrent.ScheduledThreadPoolExecutor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void closingContextReleasesResources() {
        ConfigurableApplicationContext context = new SpringApplicationBuilder(Main.class)
                .web(WebApplicationType.NONE).run();
        ScheduledThreadPoolExecutor pool = context.getBean(ScheduledThreadPoolExecutor.class);
        HttpClient httpClient = context.getBean(HttpClient.class);

        context.close();

        assertTrue(pool.isTerminated());
        assertTrue(httpClient.isTerminated());
    }
}
