package io.github.nicolasgoyon.schematicbrowser.litematica.fake.util;

import io.github.nicolasgoyon.schematicbrowser.litematica.fake.Calls;
import io.github.nicolasgoyon.schematicbrowser.litematica.fake.schematic.LitematicaSchematic;
import java.nio.file.Path;

/** A fake of the class of Litematica with the same name. */
public final class WorldUtils {
    private WorldUtils() {
    }

    public static LitematicaSchematic convertSpongeSchematicToLitematicaSchematic(Path dir, String fileName) {
        Calls.LOG.add("sponge " + fileName);
        return new LitematicaSchematic(fileName);
    }

    public static LitematicaSchematic convertStructureToLitematicaSchematic(Path dir, String fileName) {
        Calls.LOG.add("structure " + fileName);
        return new LitematicaSchematic(fileName);
    }
}
