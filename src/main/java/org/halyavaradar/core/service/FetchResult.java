package org.halyavaradar.core.service;

import org.halyavaradar.core.model.ApiRecord;

import java.util.List;

public record FetchResult(List<ApiRecord> records, int successfulSourceCount, List<String> failedSources) {
}
