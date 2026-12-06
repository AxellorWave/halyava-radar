package org.halyavaradar.core.polling;

import java.util.List;

public record PollingStatus(boolean running, List<PollingTask> tasks, int n, int t) {
}
