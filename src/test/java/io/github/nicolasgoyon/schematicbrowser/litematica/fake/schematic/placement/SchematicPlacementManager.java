package io.github.nicolasgoyon.schematicbrowser.litematica.fake.schematic.placement;

import io.github.nicolasgoyon.schematicbrowser.litematica.fake.Calls;

/** A fake of the class of Litematica with the same name. */
public final class SchematicPlacementManager {
    public void addSchematicPlacement(SchematicPlacement placement, boolean printMessages) {
        Calls.LOG.add("add " + placement.name + " " + printMessages);
    }

    public void setSelectedSchematicPlacement(SchematicPlacement placement) {
        Calls.LOG.add("select " + placement.name);
    }
}
