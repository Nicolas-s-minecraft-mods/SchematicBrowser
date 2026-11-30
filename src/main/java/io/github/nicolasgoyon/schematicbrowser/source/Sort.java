package io.github.nicolasgoyon.schematicbrowser.source;

import java.util.Locale;

/** The orders of the search results. */
public enum Sort {
    /** The most recent schematics first. */
    NEWEST,
    /** The schematics with the most downloads first. */
    POPULAR,
    /** The schematics in the order of their names. */
    NAME;

    /** Gives the translation key of the name of the order. */
    public String translationKey() {
        return "schematicbrowser.sort." + name().toLowerCase(Locale.ROOT);
    }
}
