package io.github.nicolasgoyon.schematicbrowser;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SchematicBrowserTest {
    @Test
    void modIdIsTheIdOfTheModFile() {
        assertEquals("schematicbrowser", SchematicBrowser.MOD_ID);
    }
}
