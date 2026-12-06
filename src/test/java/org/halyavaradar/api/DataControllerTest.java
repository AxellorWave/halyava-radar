package org.halyavaradar.api;

import org.halyavaradar.config.JsonMapperFactory;
import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.polling.PollingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DataControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PollingService pollingService;

    @ParameterizedTest
    @CsvSource({"/data, ", "/data?source=kursrublya, kursrublya"})
    void dataFiltersBySource(String url, String source) throws Exception {
        when(pollingService.readData(source)).thenReturn(List.of(new ApiRecord("kursrublya", "Курс USD/RUB",
                "https://kurs-rublya.ru", Instant.EPOCH, JsonMapperFactory.create().readTree("{\"rate\": 90.5}"))));

        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        [{"source": "kursrublya", "title": "Курс USD/RUB", "url": "https://kurs-rublya.ru",
                          "fetchedAt": "1970-01-01T00:00:00Z", "data": {"rate": 90.5}}]
                        """));
    }

    @Test
    void readErrorReturns500() throws Exception {
        when(pollingService.readData(null)).thenThrow(new IOException("Invalid CSV header: data/records.csv"));

        mockMvc.perform(get("/data"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Не удалось прочитать данные"));
    }
}
