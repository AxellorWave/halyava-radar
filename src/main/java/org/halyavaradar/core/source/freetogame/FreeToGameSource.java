package org.halyavaradar.core.source.freetogame;

import lombok.extern.slf4j.Slf4j;
import org.halyavaradar.core.http.ApiHttpClient;
import org.halyavaradar.core.http.QueryUri;
import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.source.ApiSource;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
public class FreeToGameSource implements ApiSource {
    private static final String SOURCE_NAME = "freetogame";
    private static final Map<String, String> REQUEST_HEADERS = Map.of("User-Agent", "HalyavaRadar/1.0");
    private static final String GAMES_URL = "https://www.freetogame.com/api/games";
    private static final String GAME_URL = "https://www.freetogame.com/api/game";

    private final ApiHttpClient httpClient;
    private final FreeToGameMapper mapper;
    private final JsonMapper jsonMapper;
    private final int maxGames;
    private final Clock clock;

    public FreeToGameSource(ApiHttpClient httpClient, FreeToGameMapper mapper, JsonMapper jsonMapper, int maxGames,
                            Clock clock) {
        if (maxGames <= 0) {
            throw new IllegalArgumentException("Game limit must be positive");
        }
        this.httpClient = httpClient;
        this.mapper = mapper;
        this.jsonMapper = jsonMapper;
        this.maxGames = maxGames;
        this.clock = clock;
    }

    @Override
    public String getName() {
        return SOURCE_NAME;
    }

    @Override
    public List<ApiRecord> fetch(Map<String, String> params) {
        log.info("Получение данных FreeToGame: параметры={}, лимит={}", params, maxGames);
        String json = httpClient.get(QueryUri.create(GAMES_URL, params), REQUEST_HEADERS);
        List<Integer> gameIds = mapper.readGameIds(json);
        List<ApiRecord> records = new ArrayList<>();
        for (int gameId : gameIds) {
            if (records.size() >= maxGames) {
                break;
            }
            FreeToGameData data = fetchGame(gameId);
            records.add(toRecord(data));
        }
        log.info("Получение данных FreeToGame завершено: доступно={}, получено={}", gameIds.size(), records.size());
        return records;
    }

    private FreeToGameData fetchGame(int gameId) {
        URI uri = URI.create(GAME_URL + "?id=" + gameId);
        String json = httpClient.get(uri, REQUEST_HEADERS);
        return mapper.toData(json);
    }

    private ApiRecord toRecord(FreeToGameData data) {
        return new ApiRecord(SOURCE_NAME, data.title(), data.profileUrl(), clock.instant(),
                jsonMapper.valueToTree(data));
    }
}
