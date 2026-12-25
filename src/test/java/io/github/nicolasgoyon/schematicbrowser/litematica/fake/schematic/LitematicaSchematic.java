package io.github.nicolasgoyon.schematicbrowser.litematica.fake.schematic;

import io.github.nicolasgoyon.schematicbrowser.litematica.fake.Calls;
import java.nio.file.Path;

/** A fake of the class of Litematica with the same name. */
public final class LitematicaSchematic {
    public final String name;

    public LitematicaSchematic(String name) {
        this.name = name;
    }

    public static LitematicaSchematic createFromFile(Path dir, String fileName) {
        Calls.LOG.add("litematic " + dir.getFileName() + "/" + fileName);
        return Calls.failRead ? null : new LitematicaSchematic(fileName);
    }
}
