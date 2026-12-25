package io.github.nicolasgoyon.schematicbrowser.download;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SafeFileNamesTest {
    @Test
    void keepsLettersDigitsAndHyphens() {
        assertEquals("Medieval_House-2", SafeFileNames.baseName("Medieval House-2"));
    }

    @Test
    void removesAccents() {
        assertEquals("Chateau_fort", SafeFileNames.baseName("Château fort"));
    }

    @Test
    void removesPathSeparatorsAndDots() {
        assertEquals("etc_passwd", SafeFileNames.baseName("../../etc/passwd"));
        assertEquals("a_b", SafeFileNames.baseName("a\\b"));
        assertEquals("C_Windows", SafeFileNames.baseName("C:\\Windows"));
    }

    @Test
    void givesTheFallbackForANameWithNoSafeCharacter() {
        assertEquals(SafeFileNames.FALLBACK, SafeFileNames.baseName("..."));
        assertEquals(SafeFileNames.FALLBACK, SafeFileNames.baseName(""));
        assertEquals(SafeFileNames.FALLBACK, SafeFileNames.baseName("城"));
    }

    @Test
    void changesTheReservedNamesOfWindows() {
        assertEquals("CON_", SafeFileNames.baseName("CON"));
        assertEquals("nul_", SafeFileNames.baseName("nul"));
    }

    @Test
    void limitsTheLength() {
        assertEquals(SafeFileNames.MAX_LENGTH, SafeFileNames.baseName("a".repeat(500)).length());
    }

    @Test
    void addsTheExtensionOfTheFormat() {
        assertEquals("tower.litematic", SafeFileNames.fileName("tower", SchematicFormat.LITEMATIC));
        assertEquals("tower_schem.schem", SafeFileNames.fileName("tower.schem", SchematicFormat.SCHEM));
    }

    @Test
    void acceptsOnlySafeSourceIds() {
        assertTrue(SafeFileNames.isSafeSourceId("createmod"));
        assertTrue(SafeFileNames.isSafeSourceId("my-source_2"));
        assertFalse(SafeFileNames.isSafeSourceId(""));
        assertFalse(SafeFileNames.isSafeSourceId(".."));
        assertFalse(SafeFileNames.isSafeSourceId("a/b"));
        assertFalse(SafeFileNames.isSafeSourceId("Upper"));
        assertFalse(SafeFileNames.isSafeSourceId("x".repeat(33)));
    }
}
