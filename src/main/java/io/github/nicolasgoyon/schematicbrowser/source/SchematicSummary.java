package io.github.nicolasgoyon.schematicbrowser.source;

import java.net.URI;
import java.util.List;
import java.util.Optional;

/**
 * A schematic in a list of search results.
 *
 * @param sourceId the id of the source
 * @param id the id of the schematic in the source
 * @param name the name of the schematic
 * @param author the name of the author
 * @param thumbnail the URI of a small picture, when the source gives one
 * @param tags the tags
 * @param site the site that has the schematic, when the source connects more than one site
 * @param page the URI of the web page of the schematic, when the source gives one
 * @param gameVersion the Minecraft version, when the source gives it
 * @param downloads the number of downloads, or -1 when the source does not give it
 */
public record SchematicSummary(
        String sourceId, String id, String name, String author, Optional<URI> thumbnail, List<Tag> tags,
        Optional<Site> site, Optional<URI> page, Optional<String> gameVersion, long downloads) {
    public SchematicSummary {
        tags = List.copyOf(tags);
    }
}
