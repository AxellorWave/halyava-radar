package org.halyavaradar.core.polling;

import java.util.Map;

public record PollingTask(String source, Map<String, String> params) {
}
