package io.github.nicolasgoyon.schematicbrowser.litematica.fake.data;

import io.github.nicolasgoyon.schematicbrowser.litematica.fake.schematic.placement.SchematicPlacementManager;
import java.io.File;

/** A fake of the class of Litematica with the same name. */
public final class DataManager {
    public static final SchematicPlacementManager MANAGER = new SchematicPlacementManager();

    private DataManager() {
    }

    public static File getSchematicsBaseDirectory() {
        return new File("custom-schematics");
    }

    public static SchematicPlacementManager getSchematicPlacementManager() {
        return MANAGER;
    }
}
