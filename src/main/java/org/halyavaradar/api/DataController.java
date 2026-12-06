package org.halyavaradar.api;

import org.halyavaradar.core.model.ApiRecord;
import org.halyavaradar.core.polling.PollingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;

@RestController
public class DataController {
    private final PollingService pollingService;

    public DataController(PollingService pollingService) {
        this.pollingService = pollingService;
    }

    @GetMapping("/data")
    public List<ApiRecord> data(@RequestParam(required = false) String source) throws IOException {
        return pollingService.readData(source);
    }
}
