package io.github.nicolasgoyon.schematicbrowser.source;

import java.util.List;

/**
 * The sources that the mod enables.
 *
 * <p>The list is empty: the mod enables a source only when the owner approves the terms of the site (issue #2).
 */
public final class Sources {
    private static final List<SchematicSource> ENABLED = List.of();

    private Sources() {
    }

    /** Gives the enabled sources. */
    public static List<SchematicSource> enabled() {
        return ENABLED;
    }
}
