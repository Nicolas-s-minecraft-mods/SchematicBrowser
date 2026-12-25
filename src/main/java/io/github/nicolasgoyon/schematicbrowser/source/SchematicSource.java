package io.github.nicolasgoyon.schematicbrowser.source;

import io.github.nicolasgoyon.schematicbrowser.download.AllowedHosts;
import java.util.List;
import java.util.Optional;

/**
 * A site with schematics. A source sends its requests on the current thread: {@link SourceClient} gives the thread,
 * the cache and the request limit.
 *
 * <p>The mod enables a source only when the terms of the site allow a third-party client.
 */
public interface SchematicSource {
    /** Gives the id of the source: 1 to 32 lowercase letters, digits, '-' and '_'. It is also its folder name. */
    String id();

    /** Gives the name of the source for the player. */
    String displayName();

    /** Gives the hosts of the source, for the requests, the pictures and the downloads. */
    AllowedHosts allowedHosts();

    /** Gives the sites that the filter shows. The list is empty for a source with one site. */
    List<Site> sites();

    /** Gives the minimum time between two requests, in milliseconds. */
    long minRequestIntervalMillis();

    /** Searches the schematics. */
    SearchPage search(SearchQuery query) throws SourceException;

    /**
     * Gives the tags that the filter shows, the most important first.
     *
     * @param siteId the id of the site, or empty for the tags of all the sites
     */
    List<Tag> tags(Optional<String> siteId) throws SourceException;

    /** Gives the details of one schematic. */
    SchematicDetails details(String schematicId) throws SourceException;
}
