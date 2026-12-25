package io.github.nicolasgoyon.schematicbrowser.source;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.schematicbrowser.download.SafeFileNames;
import io.github.nicolasgoyon.schematicbrowser.download.Transport;
import java.io.IOException;
import org.junit.jupiter.api.Test;

class SourcesTest {
    private static final Transport NO_NETWORK = (uri, timeout) -> {
        throw new IOException("No network in the tests: " + uri);
    };

    @Test
    void eachEnabledSourceHasASafeIdAndARequestLimit() {
        assertFalse(Sources.enabled(NO_NETWORK).isEmpty());
        for (SchematicSource source : Sources.enabled(NO_NETWORK)) {
            assertTrue(SafeFileNames.isSafeSourceId(source.id()), source.id());
            assertTrue(source.minRequestIntervalMillis() >= 250, source.id());
            assertTrue(!source.allowedHosts().hosts().isEmpty(), source.id());
        }
    }
}
