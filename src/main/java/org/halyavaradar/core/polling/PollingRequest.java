package org.halyavaradar.core.polling;

import org.halyavaradar.core.storage.StorageFormat;
import org.halyavaradar.core.storage.WriteMode;

import java.util.List;
import java.util.Map;

public record PollingRequest(List<String> apis, Integer n, Integer t, StorageFormat format, WriteMode mode,
                             String fileName, Map<String, List<Map<String, String>>> sources) {
}
