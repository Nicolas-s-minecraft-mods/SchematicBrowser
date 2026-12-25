package io.github.nicolasgoyon.schematicbrowser.download;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SchematicFormatTest {
    @Test
    void findsTheFormatOfAFileName() {
        assertEquals(Optional.of(SchematicFormat.LITEMATIC), SchematicFormat.fromFileName("a.Litematic"));
        assertEquals(Optional.of(SchematicFormat.SCHEM), SchematicFormat.fromFileName("a.b.schem"));
        assertEquals(Optional.of(SchematicFormat.NBT), SchematicFormat.fromExtension(".nbt"));
        assertEquals(Optional.empty(), SchematicFormat.fromFileName("a.zip"));
        assertEquals(Optional.empty(), SchematicFormat.fromFileName("litematic"));
        assertEquals(Optional.empty(), SchematicFormat.fromFileName("a."));
    }

    @Test
    void acceptsAGzipStreamWithACompoundTag() {
        assertTrue(SchematicFormat.hasSchematicContent(Fixtures.schematic()));
    }

    @Test
    void refusesOtherContent() {
        assertFalse(SchematicFormat.hasSchematicContent("<html></html>".getBytes(StandardCharsets.UTF_8)));
        assertFalse(SchematicFormat.hasSchematicContent(Fixtures.gzip(new byte[] {0x08, 0x00})));
        assertFalse(SchematicFormat.hasSchematicContent(new byte[] {0x1f, (byte) 0x8b}));
        assertFalse(SchematicFormat.hasSchematicContent(new byte[] {0x1f, (byte) 0x8b, 0x08, 0x00, 0x01}));
    }
}
