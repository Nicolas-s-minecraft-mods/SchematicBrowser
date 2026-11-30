package io.github.nicolasgoyon.schematicbrowser.download;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The folders and the file paths of the downloads.
 *
 * <p>A download goes to {@code <schematics root>/<source id>/<safe name>.<extension>}. The schematics root is the
 * {@code schematics} folder of the game folder: Litematica (Forgematica) reads its schematics there.
 */
public final class SchematicFolders {
    /** The name of the schematics folder in the game folder. */
    public static final String SCHEMATICS = "schematics";

    /** The maximum number of the suffix of a free name. */
    static final int MAX_SUFFIX = 999;

    private SchematicFolders() {
    }

    /** Gives the schematics root of a game folder. */
    public static Path schematicsRoot(Path gameFolder) {
        return gameFolder.resolve(SCHEMATICS);
    }

    /**
     * Gives the folder of a source.
     *
     * @throws DownloadException with {@link DownloadError#BAD_TARGET} when the source id is not safe
     */
    public static Path sourceFolder(Path schematicsRoot, String sourceId) throws DownloadException {
        if (!SafeFileNames.isSafeSourceId(sourceId)) {
            throw new DownloadException(DownloadError.BAD_TARGET, "Source id is not safe: " + sourceId);
        }
        Path root = schematicsRoot.toAbsolutePath().normalize();
        Path folder = root.resolve(sourceId).normalize();
        if (!folder.getParent().equals(root)) {
            throw new DownloadException(DownloadError.BAD_TARGET, "Source folder is out of the root: " + folder);
        }
        return folder;
    }

    /** Gives the path of a download, from the name that the source gives. */
    public static Path target(Path schematicsRoot, String sourceId, String sourceName, SchematicFormat format)
            throws DownloadException {
        return sourceFolder(schematicsRoot, sourceId).resolve(SafeFileNames.fileName(sourceName, format));
    }

    /**
     * Gives a path that no file uses: the path, or the path with a suffix {@code _2}, {@code _3} and more.
     *
     * @throws DownloadException with {@link DownloadError#FILE_EXISTS} when all the names to the limit are in use
     */
    public static Path freePath(Path path) throws DownloadException {
        if (!Files.exists(path)) {
            return path;
        }
        String fileName = path.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String base = dot < 0 ? fileName : fileName.substring(0, dot);
        String extension = dot < 0 ? "" : fileName.substring(dot);
        for (int i = 2; i <= MAX_SUFFIX; i++) {
            Path candidate = path.resolveSibling(base + "_" + i + extension);
            if (!Files.exists(candidate)) {
                return candidate;
            }
        }
        throw new DownloadException(DownloadError.FILE_EXISTS, "No free name for " + path);
    }
}
