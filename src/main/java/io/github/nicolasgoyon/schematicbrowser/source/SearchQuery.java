package io.github.nicolasgoyon.schematicbrowser.source;

import java.util.Optional;

/**
 * A search in a source.
 *
 * @param text the words to find. An empty text finds all the schematics.
 * @param site the id of the site, or empty for all the sites of the source
 * @param tag the id of the tag, or empty for all the tags
 * @param gameVersion the Minecraft version, or empty for all the versions
 * @param sort the order of the results
 * @param page the number of the page, from 0
 * @param pageSize the number of results on a page, from 1 to {@value #MAX_PAGE_SIZE}
 */
public record SearchQuery(
        String text, Optional<String> site, Optional<String> tag, Optional<String> gameVersion, Sort sort, int page,
        int pageSize) {
    /** The maximum number of results on a page. */
    public static final int MAX_PAGE_SIZE = 50;

    /** The default number of results on a page. */
    public static final int DEFAULT_PAGE_SIZE = 20;

    public SearchQuery {
        text = text.strip();
        if (page < 0) {
            throw new IllegalArgumentException("page < 0: " + page);
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Bad page size: " + pageSize);
        }
    }

    /** Makes the search for the first page, with no filter. */
    public static SearchQuery of(String text) {
        return new SearchQuery(text, Optional.empty(), Optional.empty(), Optional.empty(), Sort.POPULAR, 0,
                DEFAULT_PAGE_SIZE);
    }

    /** Makes the same search for another page. */
    public SearchQuery withPage(int newPage) {
        return new SearchQuery(text, site, tag, gameVersion, sort, newPage, pageSize);
    }
}
