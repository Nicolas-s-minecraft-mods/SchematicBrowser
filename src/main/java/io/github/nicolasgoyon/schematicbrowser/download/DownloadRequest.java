package io.github.nicolasgoyon.schematicbrowser.download;

import java.net.URI;
import java.nio.file.Path;

/**
 * A request to download one schematic.
 *
 * @param uri the URI of the file
 * @param sourceId the id of the source, also the name of its folder
 * @param name the name of the schematic that the source gives. The file name comes from it.
 * @param format the format of the file
 * @param schematicsRoot the schematics folder of the game
 * @param existingFile what the download does when the file exists
 */
public record DownloadRequest(
        URI uri, String sourceId, String name, SchematicFormat format, Path schematicsRoot,
        ExistingFile existingFile) {
}
