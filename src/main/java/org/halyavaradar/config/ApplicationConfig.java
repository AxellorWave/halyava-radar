package org.halyavaradar.config;

import org.halyavaradar.core.http.ApiHttpClient;
import org.halyavaradar.core.polling.PollingScheduler;
import org.halyavaradar.core.polling.PollingService;
import org.halyavaradar.core.service.StorageServiceFactory;
import org.halyavaradar.core.source.SourceRegistry;
import org.halyavaradar.core.source.cheapshark.CheapSharkMapper;
import org.halyavaradar.core.source.cheapshark.CheapSharkSource;
import org.halyavaradar.core.source.freetogame.FreeToGameMapper;
import org.halyavaradar.core.source.freetogame.FreeToGameSource;
import org.halyavaradar.core.source.kursrublya.KursRublyaMapper;
import org.halyavaradar.core.source.kursrublya.KursRublyaSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ScheduledThreadPoolExecutor;

@Configuration
@EnableConfigurationProperties(PollingProperties.class)
public class ApplicationConfig {
    @Bean
    public JsonMapper jsonMapper() {
        return JsonMapperFactory.create();
    }

    @Bean
    public HttpClient httpClient() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Bean
    public ApiHttpClient apiHttpClient(HttpClient httpClient) {
        return new ApiHttpClient(httpClient, Duration.ofSeconds(20));
    }

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public SourceRegistry sourceRegistry(ApiHttpClient apiHttpClient, JsonMapper jsonMapper, Clock clock) {
        CheapSharkSource cheapSharkSource = new CheapSharkSource(apiHttpClient, new CheapSharkMapper(jsonMapper),
                jsonMapper, clock);
        FreeToGameSource freeToGameSource = new FreeToGameSource(apiHttpClient, new FreeToGameMapper(jsonMapper),
                jsonMapper, 2, clock);
        KursRublyaSource kursRublyaSource = new KursRublyaSource(apiHttpClient, new KursRublyaMapper(jsonMapper),
                jsonMapper, clock);

        return new SourceRegistry(List.of(cheapSharkSource, freeToGameSource, kursRublyaSource));
    }

    @Bean
    public ScheduledThreadPoolExecutor pollingPool(PollingProperties properties) {
        return new ScheduledThreadPoolExecutor(properties.maxConcurrentTasks(),
                Thread.ofPlatform().name("polling-", 1).factory());
    }

    @Bean
    public PollingScheduler pollingScheduler(ScheduledThreadPoolExecutor pollingPool, Clock clock) {
        return new PollingScheduler(pollingPool, clock);
    }

    @Bean
    public StorageServiceFactory storageServiceFactory(JsonMapper jsonMapper) {
        return new StorageServiceFactory(jsonMapper);
    }

    @Bean(destroyMethod = "stop")
    public PollingService pollingService(PollingProperties pollingProperties, SourceRegistry sourceRegistry,
                                         StorageServiceFactory storageServiceFactory,
                                         PollingScheduler pollingScheduler, Clock clock) {
        return new PollingService(pollingProperties, sourceRegistry, storageServiceFactory, pollingScheduler, clock);
    }
}
