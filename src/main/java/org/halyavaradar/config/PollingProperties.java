package org.halyavaradar.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.halyavaradar.core.storage.StorageFormat;
import org.halyavaradar.core.storage.WriteMode;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

@Validated
@ConfigurationProperties("polling")
public record PollingProperties(@NotNull @Min(1) Integer maxConcurrentTasks, @NotNull @Min(1) Integer maxThreads,
                                @NotNull @Min(0) Integer intervalSeconds,
                                @NotNull StorageFormat format, @NotNull WriteMode mode, @NotNull Path filePath,
                                @NotEmpty Map<String, @NotEmpty List<Map<String, String>>> sources) {
}
