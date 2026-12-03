package io.github.nicolasgoyon.schematicbrowser.source;

import java.util.Locale;

/** A failed request to a source, with a text key for the player. */
public final class SourceException extends Exception {
    private static final long serialVersionUID = 1L;

    /** The causes of a failed request. */
    public enum Cause {
        /** The connection fails or takes too much time. */
        NETWORK,
        /** The source refuses the request: the request limit or an HTTP error. */
        REFUSED,
        /** The answer of the source has an unknown form. */
        BAD_ANSWER,
        /** The source has no schematic with this id. */
        NOT_FOUND,
        /** The schematic has no file in a format that the mod accepts. */
        NO_FILE;

        /** Gives the translation key of the text for the player. */
        public String translationKey() {
            return "schematicbrowser.source.error." + name().toLowerCase(Locale.ROOT);
        }
    }

    private final Cause reason;

    public SourceException(Cause cause, String message) {
        super(message);
        this.reason = cause;
    }

    public SourceException(Cause cause, String message, Throwable error) {
        super(message, error);
        this.reason = cause;
    }

    /** Gives the cause of the failure. */
    public Cause reason() {
        return reason;
    }
}
