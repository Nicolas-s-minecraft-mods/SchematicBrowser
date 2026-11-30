package io.github.nicolasgoyon.schematicbrowser.litematica.fake.data;

import io.github.nicolasgoyon.schematicbrowser.litematica.fake.Calls;
import io.github.nicolasgoyon.schematicbrowser.litematica.fake.schematic.LitematicaSchematic;

/** A fake of the class of Litematica with the same name. */
public final class SchematicHolder {
    private static final SchematicHolder INSTANCE = new SchematicHolder();

    public static SchematicHolder getInstance() {
        return INSTANCE;
    }

    public void addSchematic(LitematicaSchematic schematic, boolean allowDuplicates) {
        Calls.LOG.add("hold " + schematic.name + " " + allowDuplicates);
    }
}
