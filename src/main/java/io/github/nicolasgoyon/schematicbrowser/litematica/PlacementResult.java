package io.github.nicolasgoyon.schematicbrowser.litematica;

import java.util.Locale;

/** The result of a request to load a schematic in Litematica (Forgematica). */
public enum PlacementResult {
    /** Litematica loads the schematic and makes a placement at the player. */
    PLACED,
    /** Litematica is not installed. The file stays in the schematics folder. */
    MISSING,
    /** Litematica is installed, but its API is not the expected API. */
    INCOMPATIBLE,
    /** Litematica cannot read the file. */
    LOAD_FAILED;

    /** Gives the translation key of the message for the player. The message has one argument: the file name. */
    public String translationKey() {
        return "schematicbrowser.litematica." + name().toLowerCase(Locale.ROOT);
    }
}
