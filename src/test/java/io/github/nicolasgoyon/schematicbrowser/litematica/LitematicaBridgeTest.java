package io.github.nicolasgoyon.schematicbrowser.litematica;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.schematicbrowser.litematica.fake.Calls;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LitematicaBridgeTest {
    private static final String FAKE = "io.github.nicolasgoyon.schematicbrowser.litematica.fake";
    private static final Path FILE = Path.of("game", "schematics", "test", "Big_House.litematic");

    private final LitematicaBridge fake = LitematicaBridge.create(FAKE, Class::forName);

    @BeforeEach
    void reset() {
        Calls.reset();
    }

    @Test
    void withNoLitematicaTheFileStaysInTheGameFolder() {
        LitematicaBridge none = LitematicaBridge.create("no.such.mod", Class::forName);
        assertFalse(none.isInstalled());
        assertFalse(none.isAvailable());
        assertEquals(Path.of("game", "schematics"), none.schematicsRoot(Path.of("game")));
        assertEquals(PlacementResult.MISSING, none.place(FILE, BlockPos.ZERO));
    }

    @Test
    void theRealLitematicaIsNotInTheTests() {
        assertFalse(LitematicaBridge.create().isInstalled());
    }

    @Test
    void anOtherApiIsIncompatible() {
        LitematicaBridge other = LitematicaBridge.create(FAKE, name -> {
            if (name.endsWith(".SchematicHolder")) {
                throw new ClassNotFoundException(name);
            }
            return Class.forName(name);
        });
        assertTrue(other.isInstalled());
        assertFalse(other.isAvailable());
        assertEquals(PlacementResult.INCOMPATIBLE, other.place(FILE, BlockPos.ZERO));
    }

    @Test
    void usesTheSchematicsFolderOfLitematica() {
        assertTrue(fake.isAvailable());
        assertEquals(Path.of("custom-schematics"), fake.schematicsRoot(Path.of("game")));
    }

    @Test
    void loadsTheFileAndMakesASelectedPlacementAtThePosition() {
        assertEquals(PlacementResult.PLACED, fake.place(FILE, new BlockPos(1, 64, -3)));
        assertEquals(List.of(
                "litematic test/Big_House.litematic",
                "hold Big_House.litematic true",
                "place Big_House at 1,64,-3 true true",
                "add Big_House true",
                "select Big_House"), Calls.LOG);
    }

    @Test
    void usesTheReaderOfTheFormat() {
        fake.place(Path.of("a", "tower.schem"), BlockPos.ZERO);
        fake.place(Path.of("a", "well.nbt"), BlockPos.ZERO);
        assertEquals("sponge tower.schem", Calls.LOG.get(0));
        assertEquals("structure well.nbt", Calls.LOG.get(5));
    }

    @Test
    void aFileThatLitematicaCannotReadMakesNoPlacement() {
        Calls.failRead = true;
        assertEquals(PlacementResult.LOAD_FAILED, fake.place(FILE, BlockPos.ZERO));
        assertEquals(List.of("litematic test/Big_House.litematic"), Calls.LOG);
    }
}
