package org.halyavaradar.core.http;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;

public final class QueryUri {
    private QueryUri() {
    }

    public static URI create(String baseUrl, Map<String, String> params) {
        String query = params.entrySet().stream()
                .map(param -> URLEncoder.encode(param.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(param.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        return URI.create(query.isEmpty() ? baseUrl : baseUrl + "?" + query);
    }
}
