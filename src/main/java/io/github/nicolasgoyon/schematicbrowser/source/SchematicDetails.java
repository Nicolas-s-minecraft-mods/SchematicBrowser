package io.github.nicolasgoyon.schematicbrowser.source;

import io.github.nicolasgoyon.schematicbrowser.download.SchematicFormat;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The details of one schematic.
 *
 * @param summary the data of the list of results
 * @param description the description, in plain text
 * @param pictures the URIs of the pictures
 * @param size the size in blocks (x, y, z), when the source gives it
 * @param materials the number of each block, by block id, when the source gives them
 * @param license the license of the schematic, when the source gives it
 * @param download the URI of the file
 * @param format the format of the file
 */
public record SchematicDetails(
        SchematicSummary summary, String description, List<URI> pictures, Optional<Size> size,
        Map<String, Integer> materials, Optional<String> license, URI download, SchematicFormat format) {
    public SchematicDetails {
        pictures = List.copyOf(pictures);
        materials = Map.copyOf(materials);
    }

    /** A size in blocks. */
    public record Size(int x, int y, int z) {
    }
}
