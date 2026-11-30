package io.github.nicolasgoyon.schematicbrowser.source;

import java.util.List;

/**
 * One page of search results.
 *
 * @param items the results of the page
 * @param page the number of the page, from 0
 * @param pageCount the number of pages, or -1 when the source does not give it
 */
public record SearchPage(List<SchematicSummary> items, int page, int pageCount) {
    public SearchPage {
        items = List.copyOf(items);
    }

    /** Tells if a next page exists. With no page count, a full page tells that a next page can exist. */
    public boolean hasNext(int pageSize) {
        return pageCount < 0 ? items.size() >= pageSize : page + 1 < pageCount;
    }
}
