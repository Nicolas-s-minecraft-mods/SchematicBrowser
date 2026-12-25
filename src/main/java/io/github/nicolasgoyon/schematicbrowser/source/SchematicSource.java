package io.github.nicolasgoyon.schematicbrowser.source;

import io.github.nicolasgoyon.schematicbrowser.download.AllowedHosts;
import java.util.List;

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

    /** Gives the categories that the filter shows. */
    List<String> categories();

    /** Gives the minimum time between two requests, in milliseconds. */
    long minRequestIntervalMillis();

    /** Searches the schematics. */
    SearchPage search(SearchQuery query) throws SourceException;

    /** Gives the details of one schematic. */
    SchematicDetails details(String schematicId) throws SourceException;
}
