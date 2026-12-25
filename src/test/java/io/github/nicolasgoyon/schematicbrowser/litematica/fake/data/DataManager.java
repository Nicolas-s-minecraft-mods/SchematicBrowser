package io.github.nicolasgoyon.schematicbrowser.litematica.fake.data;

import io.github.nicolasgoyon.schematicbrowser.litematica.fake.schematic.placement.SchematicPlacementManager;
import java.nio.file.Path;

/** A fake of the class of Litematica with the same name. */
public final class DataManager {
    public static final SchematicPlacementManager MANAGER = new SchematicPlacementManager();

    private DataManager() {
    }

    public static Path getSchematicsBaseDirectory() {
        return Path.of("custom-schematics");
    }

    public static SchematicPlacementManager getSchematicPlacementManager() {
        return MANAGER;
    }
}
