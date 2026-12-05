package org.halyavaradar.config;

import org.halyavaradar.core.http.ApiHttpClient;
import org.halyavaradar.core.service.ApiAggregator;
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

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.List;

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
                jsonMapper,
                URI.create("https://www.cheapshark.com/api/1.0/deals?storeID=7&upperPrice=10&pageSize=2&onSale=1"),
                URI.create("https://www.cheapshark.com/api/1.0/deals?upperPrice=0&pageSize=2"),
                clock);
        FreeToGameSource freeToGameSource = new FreeToGameSource(apiHttpClient, new FreeToGameMapper(jsonMapper),
                jsonMapper,
                URI.create("https://www.freetogame.com/api/games?platform=pc&category=shooter&sort-by=release-date"),
                2, clock);
        KursRublyaSource kursRublyaSource = new KursRublyaSource(apiHttpClient, new KursRublyaMapper(jsonMapper),
                jsonMapper, URI.create("https://kurs-rublya.ru/api/v1/rates/USD/series/?limit=3"), clock);

        return new SourceRegistry(List.of(cheapSharkSource, freeToGameSource, kursRublyaSource));
    }

    @Bean
    public ApiAggregator apiAggregator(SourceRegistry sourceRegistry) {
        return new ApiAggregator(sourceRegistry);
    }

    @Bean
    public StorageServiceFactory storageServiceFactory(JsonMapper jsonMapper) {
        return new StorageServiceFactory(jsonMapper);
    }
}
