package org.halyavaradar.core.source.cheapshark;

import lombok.extern.slf4j.Slf4j;
import org.halyavaradar.core.http.ApiHttpClient;
import org.halyavaradar.core.http.QueryUri;
import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.source.ApiSource;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.Clock;
import java.util.*;

@Slf4j
public class CheapSharkSource implements ApiSource {
    private static final String SOURCE_NAME = "cheapshark";
    private static final Map<String, String> REQUEST_HEADERS = Map.of("User-Agent", "HalyavaRadar/1.0");
    private static final String STORES_URL = "https://www.cheapshark.com/api/1.0/stores";
    private static final String DEALS_URL = "https://www.cheapshark.com/api/1.0/deals";

    private final ApiHttpClient httpClient;
    private final CheapSharkMapper mapper;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public CheapSharkSource(ApiHttpClient httpClient, CheapSharkMapper mapper, JsonMapper jsonMapper, Clock clock) {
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
        log.info("Получение данных CheapShark: параметры={}", params);
        Map<String, String> storeNames = fetchStoreNames();
        List<String> dealIds = fetchDealIds(params);
        List<ApiRecord> records = new ArrayList<>();
        for (String dealId : dealIds) {
            CheapSharkData data = fetchDeal(dealId, storeNames);
            if (data.salePrice().signum() == 0 || data.salePrice().compareTo(data.retailPrice()) < 0) {
                records.add(toRecord(data));
            }
        }
        log.info("Получение данных CheapShark завершено: предложений={}, получено={}, пропущено={}",
                dealIds.size(), records.size(), dealIds.size() - records.size());
        return records;
    }

    private Map<String, String> fetchStoreNames() {
        URI uri = URI.create(STORES_URL);
        String json = httpClient.get(uri, REQUEST_HEADERS);
        return mapper.readStoreNames(json);
    }

    private List<String> fetchDealIds(Map<String, String> params) {
        String json = httpClient.get(QueryUri.create(DEALS_URL, params), REQUEST_HEADERS);
        return mapper.readDealIds(json);
    }

    private CheapSharkData fetchDeal(String dealId, Map<String, String> storeNames) {
        URI uri = URI.create(DEALS_URL + "?id=" + dealId);
        String json = httpClient.get(uri, REQUEST_HEADERS);
        return mapper.toData(dealId, json, storeNames);
    }

    private ApiRecord toRecord(CheapSharkData data) {
        return new ApiRecord(SOURCE_NAME, data.title(), "https://www.cheapshark.com/redirect?dealID=" + data.dealId(),
                clock.instant(), jsonMapper.valueToTree(data));
    }
}
