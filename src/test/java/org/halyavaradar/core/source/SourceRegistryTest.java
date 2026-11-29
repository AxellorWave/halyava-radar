package org.halyavaradar.core.source;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SourceRegistryTest {
    private ApiSource source() {
        ApiSource source = mock(ApiSource.class);
        when(source.getName()).thenReturn("test");
        return source;
    }

    @Test
    void findRegisteredSource() {
        ApiSource source = source();
        SourceRegistry registry = new SourceRegistry(List.of(source));
        assertSame(source, registry.getSource("test"));
        assertThrows(IllegalArgumentException.class, () -> registry.getSource("unknown"));
    }

    @Test
    void rejectDuplicateNames() {
        assertThrows(IllegalArgumentException.class, () -> new SourceRegistry(List.of(source(), source())));
    }

    @Test
    void namesCannotRemoveSources() {
        SourceRegistry registry = new SourceRegistry(List.of(source()));
        assertThrows(UnsupportedOperationException.class, () -> registry.getSourceNames().clear());
        assertNotNull(registry.getSource("test"));
    }
}
