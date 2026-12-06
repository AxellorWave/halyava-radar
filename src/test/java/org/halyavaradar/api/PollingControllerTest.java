package org.halyavaradar.api;

import org.halyavaradar.core.polling.InvalidPollingRequestException;
import org.halyavaradar.core.polling.PollingAlreadyRunningException;
import org.halyavaradar.core.polling.PollingRequest;
import org.halyavaradar.core.polling.PollingService;
import org.halyavaradar.core.polling.PollingStatus;
import org.halyavaradar.core.polling.PollingTask;
import org.halyavaradar.core.storage.StorageFormat;
import org.halyavaradar.core.storage.WriteMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PollingControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PollingService pollingService;

    @Test
    void startWithoutBodyUsesDefaults() throws Exception {
        when(pollingService.status()).thenReturn(new PollingStatus(true,
                List.of(new PollingTask("kursrublya", Map.of("currency", "USD"))), 3, 10));

        mockMvc.perform(post("/polling/start"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"running": true, "tasks": [{"source": "kursrublya", "params": {"currency": "USD"}}],
                         "n": 3, "t": 10}
                        """));
        verify(pollingService).start(new PollingRequest(null, null, null, null, null, null, null));
    }

    @Test
    void startPassesBody() throws Exception {
        mockMvc.perform(post("/polling/start").contentType(MediaType.APPLICATION_JSON).content("""
                        {"apis": ["kursrublya"], "n": 2, "t": 0, "format": "csv", "mode": "append",
                         "fileName": "rates", "sources": {"kursrublya": [{"currency": "EUR", "limit": "3"}]}}
                        """))
                .andExpect(status().isOk());

        verify(pollingService).start(new PollingRequest(List.of("kursrublya"), 2, 0, StorageFormat.CSV,
                WriteMode.APPEND, "rates", Map.of("kursrublya", List.of(Map.of("currency", "EUR", "limit", "3")))));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"n": 2                   | Некорректное тело запроса
            {"n": "abc"}              | Некорректное тело запроса
            {"format": "xml"}         | Некорректное тело запроса
            {"aips": ["kursrublya"]}  | Некорректное тело запроса
            {"apis": ["weather"]}     | Неверные параметры запроса
            """)
    void badRequestReturns400(String body, String error) throws Exception {
        doThrow(new InvalidPollingRequestException("Source weather does not exist")).when(pollingService).start(any());

        mockMvc.perform(post("/polling/start").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(error))
                .andExpect(jsonPath("$.details").isNotEmpty());
    }

    @Test
    void secondStartReturns409() throws Exception {
        doThrow(new PollingAlreadyRunningException("Polling is already running")).when(pollingService).start(any());

        mockMvc.perform(post("/polling/start"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Опрос уже запущен"));
    }

    @Test
    void stopReturnsStatus() throws Exception {
        when(pollingService.status()).thenReturn(new PollingStatus(false, List.of(), 3, 10));

        mockMvc.perform(post("/polling/stop"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"running": false, "tasks": [], "n": 3, "t": 10}
                        """));
        verify(pollingService).stop();
    }

    @Test
    void statusReturnsTasks() throws Exception {
        PollingTask usd = new PollingTask("kursrublya", Map.of("currency", "USD"));
        when(pollingService.status()).thenReturn(new PollingStatus(true, List.of(usd, usd), 2, 0));

        mockMvc.perform(get("/polling/status"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"running": true, "n": 2, "t": 0, "tasks": [
                          {"source": "kursrublya", "params": {"currency": "USD"}},
                          {"source": "kursrublya", "params": {"currency": "USD"}}]}
                        """));
    }
}
