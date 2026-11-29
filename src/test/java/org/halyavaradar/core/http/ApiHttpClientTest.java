package org.halyavaradar.core.http;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ApiHttpClientTest {
    private final URI uri = URI.create("https://example.com/api");
    private final HttpClient http = mock(HttpClient.class);
    private final ApiHttpClient client = new ApiHttpClient(http, Duration.ofSeconds(20));
    private HttpResponse<String> response;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        response = mock(HttpResponse.class);
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
    }

    @Test
    void sendGetWithHeadersAndTimeout() throws Exception {
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("[]");

        assertEquals("[]", client.get(uri, Map.of("Accept", "application/json")));

        ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(captor.capture(), any());
        HttpRequest request = captor.getValue();
        assertEquals(uri, request.uri());
        assertEquals("GET", request.method());
        assertEquals(Duration.ofSeconds(20), request.timeout().orElseThrow());
        assertEquals("application/json", request.headers().firstValue("Accept").orElseThrow());
    }

    @Test
    void rejectServerError() {
        when(response.statusCode()).thenReturn(500);
        assertThrows(ApiRequestException.class, () -> client.get(uri, Map.of()));
    }

    @Test
    void preserveTimeoutCause() throws Exception {
        HttpTimeoutException timeout = new HttpTimeoutException("Timeout");
        when(http.send(any(HttpRequest.class), any())).thenThrow(timeout);

        ApiRequestException error = assertThrows(ApiRequestException.class, () -> client.get(uri, Map.of()));

        assertSame(timeout, error.getCause());
    }

    @Test
    void restoreInterruptFlag() throws Exception {
        InterruptedException interrupted = new InterruptedException();
        when(http.send(any(HttpRequest.class), any())).thenThrow(interrupted);

        try {
            ApiRequestException error = assertThrows(ApiRequestException.class, () -> client.get(uri, Map.of()));
            assertSame(interrupted, error.getCause());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }
}
