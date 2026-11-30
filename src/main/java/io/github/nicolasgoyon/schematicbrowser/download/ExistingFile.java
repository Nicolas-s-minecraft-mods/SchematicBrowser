package io.github.nicolasgoyon.schematicbrowser.download;

/** What the download does when a file with the same name exists. */
public enum ExistingFile {
    /** The download stops with {@link DownloadError#FILE_EXISTS}. The screen then asks the player. */
    STOP,
    /** The download writes the file with a free name, for example {@code house_2.litematic}. */
    KEEP_BOTH,
    /** The download replaces the existing file. The player selects this choice. */
    REPLACE
}
