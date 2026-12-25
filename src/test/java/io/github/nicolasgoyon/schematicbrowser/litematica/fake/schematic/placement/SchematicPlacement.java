package io.github.nicolasgoyon.schematicbrowser.litematica.fake.schematic.placement;

import io.github.nicolasgoyon.schematicbrowser.litematica.fake.Calls;
import io.github.nicolasgoyon.schematicbrowser.litematica.fake.schematic.LitematicaSchematic;
import net.minecraft.core.BlockPos;

/** A fake of the class of Litematica with the same name. */
public final class SchematicPlacement {
    public final String name;

    private SchematicPlacement(String name) {
        this.name = name;
    }

    public static SchematicPlacement createFor(
            LitematicaSchematic schematic, BlockPos origin, String name, boolean enabled, boolean enableRender) {
        Calls.LOG.add("place " + name + " at " + origin.getX() + "," + origin.getY() + "," + origin.getZ() + " "
                + enabled + " " + enableRender);
        return new SchematicPlacement(name);
    }
}
