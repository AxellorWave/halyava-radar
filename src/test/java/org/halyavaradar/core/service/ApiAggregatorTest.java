package org.halyavaradar.core.service;

import org.halyavaradar.core.http.ApiRequestException;
import org.halyavaradar.core.source.ApiSource;
import org.halyavaradar.core.source.SourceRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ApiAggregatorTest {
    private final ApiSource source = mock(ApiSource.class);

    private ApiAggregator aggregator() {
        when(source.getName()).thenReturn("test");
        return new ApiAggregator(new SourceRegistry(List.of(source)));
    }

    @Test
    void emptyResponseIsSuccess() {
        when(source.fetch()).thenReturn(List.of());

        FetchResult result = aggregator().fetch(Set.of("test"));

        assertEquals(1, result.successfulSourceCount());
        assertTrue(result.records().isEmpty());
        assertTrue(result.failedSources().isEmpty());
    }

    @Test
    void failedSourceIsReported() {
        when(source.fetch()).thenThrow(new ApiRequestException("Offline", null));

        FetchResult result = aggregator().fetch(Set.of("test"));

        assertEquals(0, result.successfulSourceCount());
        assertEquals(List.of("test"), result.failedSources());
    }

    @Test
    void nullResponseIsFailure() {
        when(source.fetch()).thenReturn(null);

        FetchResult result = aggregator().fetch(Set.of("test"));

        assertEquals(0, result.successfulSourceCount());
        assertEquals(List.of("test"), result.failedSources());
    }

    @Test
    void unexpectedErrorIsNotSwallowed() {
        when(source.fetch()).thenThrow(new UnsupportedOperationException());
        assertThrows(UnsupportedOperationException.class, () -> aggregator().fetch(Set.of("test")));
    }
}
