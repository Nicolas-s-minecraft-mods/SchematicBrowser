package io.github.nicolasgoyon.schematicbrowser.download;

/** A failed download, with its cause for the player. */
public final class DownloadException extends Exception {
    private static final long serialVersionUID = 1L;

    private final DownloadError error;

    public DownloadException(DownloadError error, String message) {
        super(message);
        this.error = error;
    }

    public DownloadException(DownloadError error, String message, Throwable cause) {
        super(message, cause);
        this.error = error;
    }

    /** Gives the cause of the failure. */
    public DownloadError error() {
        return error;
    }
}
