package io.github.nicolasgoyon.schematicbrowser.source;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.schematicbrowser.download.SafeFileNames;
import org.junit.jupiter.api.Test;

class SourcesTest {
    @Test
    void eachEnabledSourceHasASafeIdAndARequestLimit() {
        for (SchematicSource source : Sources.enabled()) {
            assertTrue(SafeFileNames.isSafeSourceId(source.id()), source.id());
            assertTrue(source.minRequestIntervalMillis() >= 250, source.id());
            assertTrue(!source.allowedHosts().hosts().isEmpty(), source.id());
        }
    }
}
