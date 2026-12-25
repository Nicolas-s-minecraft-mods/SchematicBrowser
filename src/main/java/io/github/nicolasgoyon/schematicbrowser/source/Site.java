package io.github.nicolasgoyon.schematicbrowser.source;

/**
 * A site that a source connects. A source with one site has no site filter.
 *
 * @param id the id of the site in the source
 * @param name the name for the player
 */
public record Site(String id, String name) {
}
