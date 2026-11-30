package io.github.nicolasgoyon.schematicbrowser.litematica.fake.util;

import io.github.nicolasgoyon.schematicbrowser.litematica.fake.Calls;
import io.github.nicolasgoyon.schematicbrowser.litematica.fake.schematic.LitematicaSchematic;
import java.io.File;

/** A fake of the class of Litematica with the same name. */
public final class WorldUtils {
    private WorldUtils() {
    }

    public static LitematicaSchematic convertSpongeSchematicToLitematicaSchematic(File dir, String fileName) {
        Calls.LOG.add("sponge " + fileName);
        return new LitematicaSchematic(fileName);
    }

    public static LitematicaSchematic convertStructureToLitematicaSchematic(File dir, String fileName) {
        Calls.LOG.add("structure " + fileName);
        return new LitematicaSchematic(fileName);
    }
}
