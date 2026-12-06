package org.halyavaradar.api;

import org.halyavaradar.core.polling.PollingRequest;
import org.halyavaradar.core.polling.PollingService;
import org.halyavaradar.core.polling.PollingStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/polling")
public class PollingController {
    private static final PollingRequest EMPTY_REQUEST = new PollingRequest(null, null, null, null, null, null, null);

    private final PollingService pollingService;

    public PollingController(PollingService pollingService) {
        this.pollingService = pollingService;
    }

    @PostMapping("/start")
    public PollingStatus start(@RequestBody(required = false) PollingRequest request) {
        pollingService.start(request == null ? EMPTY_REQUEST : request);
        return pollingService.status();
    }

    @PostMapping("/stop")
    public PollingStatus stop() {
        pollingService.stop();
        return pollingService.status();
    }

    @GetMapping("/status")
    public PollingStatus status() {
        return pollingService.status();
    }
}
