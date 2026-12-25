package io.github.nicolasgoyon.schematicbrowser.source;

import io.github.nicolasgoyon.schematicbrowser.download.Transport;
import java.util.List;

/**
 * The sources that the mod enables.
 *
 * <p>The mod enables a source only when the site gives a documented public API, or states that it allows automated
 * access. The enabled sources are:
 *
 * <ul>
 *   <li>{@link MinemevSource}: the public API of MineMev, with the posts of RedenMC, Choculaterie and MCodex.
 *   <li>{@link ModrinthSource}: the buildings in the packs of Modrinth that have an open license.
 * </ul>
 */
public final class Sources {
    private Sources() {
    }

    /** Makes the enabled sources, in order. They send their requests with the transport. */
    public static List<SchematicSource> enabled(Transport transport) {
        return List.of(new MinemevSource(transport), new ModrinthSource());
    }
}
