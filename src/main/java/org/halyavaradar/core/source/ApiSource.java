package org.halyavaradar.core.source;

import org.halyavaradar.core.model.ApiRecord;

import java.util.List;
import java.util.Map;

public interface ApiSource {
    String getName();

    List<ApiRecord> fetch(Map<String, String> params);
}
