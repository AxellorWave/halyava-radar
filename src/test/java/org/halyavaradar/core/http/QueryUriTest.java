package org.halyavaradar.core.http;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QueryUriTest {
    static Stream<Arguments> params() {
        Map<String, String> twoParams = new LinkedHashMap<>();
        twoParams.put("platform", "pc");
        twoParams.put("sort-by", "release-date");
        return Stream.of(
                Arguments.of(Map.of(), "https://example.com/api"),
                Arguments.of(twoParams, "https://example.com/api?platform=pc&sort-by=release-date"),
                Arguments.of(Map.of("title", "half life"), "https://example.com/api?title=half+life"),
                Arguments.of(Map.of("title", "a&b=c"), "https://example.com/api?title=a%26b%3Dc"),
                Arguments.of(Map.of("title", "игра"), "https://example.com/api?title=%D0%B8%D0%B3%D1%80%D0%B0"));
    }

    @ParameterizedTest
    @MethodSource("params")
    void createsUri(Map<String, String> params, String expected) {
        assertEquals(URI.create(expected), QueryUri.create("https://example.com/api", params));
    }
}
