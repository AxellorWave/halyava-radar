package org.halyavaradar.core.source.kursrublya;

import lombok.extern.slf4j.Slf4j;
import org.halyavaradar.core.http.ApiHttpClient;
import org.halyavaradar.core.http.QueryUri;
import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.source.ApiSource;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
public class KursRublyaSource implements ApiSource {
    private static final String SOURCE_NAME = "kursrublya";
    private static final Map<String, String> REQUEST_HEADERS = Map.of("User-Agent", "HalyavaRadar/1.0");
    private static final String RATES_URL = "https://kurs-rublya.ru/api/v1/rates/";

    private final ApiHttpClient httpClient;
    private final KursRublyaMapper mapper;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public KursRublyaSource(ApiHttpClient httpClient, KursRublyaMapper mapper, JsonMapper jsonMapper, Clock clock) {
        this.httpClient = httpClient;
        this.mapper = mapper;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    @Override
    public String getName() {
        return SOURCE_NAME;
    }

    @Override
    public List<ApiRecord> fetch(Map<String, String> params) {
        log.info("Получение истории курсов KursRublya: параметры={}", params);
        String currency = params.get("currency");
        if (currency == null) {
            throw new IllegalArgumentException("Parameter currency is required");
        }
        Map<String, String> query = new LinkedHashMap<>(params);
        query.remove("currency");
        URI uri = QueryUri.create(RATES_URL + URLEncoder.encode(currency, StandardCharsets.UTF_8) + "/series/", query);
        KursRublyaData data = mapper.toData(httpClient.get(uri, REQUEST_HEADERS));
        if (data.points().isEmpty()) {
            log.info("Получение данных KursRublya завершено: валюта={}, точек=0, записей=0", data.currencyCode());
            return List.of();
        }
        ApiRecord record = new ApiRecord(SOURCE_NAME, "Курс " + data.currencyCode() + "/" + data.quoteCurrency(),
                data.siteUrl(), clock.instant(), jsonMapper.valueToTree(data));
        log.info("Получение данных KursRublya завершено: валюта={}, точек={}, записей=1",
                data.currencyCode(), data.points().size());
        return List.of(record);
    }
}
