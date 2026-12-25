package io.github.nicolasgoyon.schematicbrowser.download;

import java.util.Locale;

/** The causes of a failed download. Each cause has a text for the player. */
public enum DownloadError {
    /** The URI is not HTTPS, or its host is not in the list of allowed hosts. */
    HOST_NOT_ALLOWED,
    /** The server sends more redirects than the limit. */
    TOO_MANY_REDIRECTS,
    /** The server gives an HTTP status that is not a success. */
    HTTP_STATUS,
    /** The file is larger than the size limit. */
    TOO_LARGE,
    /** The file is not a schematic (no GZIP stream with an NBT compound tag). */
    NOT_A_SCHEMATIC,
    /** A file with the same name exists, and the request does not allow a replacement. */
    FILE_EXISTS,
    /** The source id or the target folder is not safe. */
    BAD_TARGET,
    /** The download takes more time than the limit. */
    TIMEOUT,
    /** The connection to the server fails. */
    NETWORK,
    /** The mod cannot write the file. */
    WRITE;

    /** Gives the translation key of the text for the player. */
    public String translationKey() {
        return "schematicbrowser.download.error." + name().toLowerCase(Locale.ROOT);
    }
}
