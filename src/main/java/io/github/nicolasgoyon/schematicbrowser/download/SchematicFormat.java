package io.github.nicolasgoyon.schematicbrowser.download;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Optional;
import java.util.zip.GZIPInputStream;

/**
 * The schematic file formats that the mod accepts.
 *
 * <p>The three formats are NBT files with GZIP compression. The root tag of the file is a compound tag.
 */
public enum SchematicFormat {
    /** The format of Litematica. */
    LITEMATIC("litematic"),
    /** The Sponge schematic format of WorldEdit. */
    SCHEM("schem"),
    /** The structure format of vanilla Minecraft (structure block). */
    NBT("nbt");

    private static final int GZIP_MAGIC_1 = 0x1f;
    private static final int GZIP_MAGIC_2 = 0x8b;
    private static final int NBT_COMPOUND = 0x0a;

    private final String extension;

    SchematicFormat(String extension) {
        this.extension = extension;
    }

    /** Gives the file extension, with no dot. */
    public String extension() {
        return extension;
    }

    /** Gives the format of a file extension, with or without a dot. The case is not important. */
    public static Optional<SchematicFormat> fromExtension(String extension) {
        String clean = extension.toLowerCase(Locale.ROOT);
        if (clean.startsWith(".")) {
            clean = clean.substring(1);
        }
        for (SchematicFormat format : values()) {
            if (format.extension.equals(clean)) {
                return Optional.of(format);
            }
        }
        return Optional.empty();
    }

    /**
     * Gives the format of a file name from its extension.
     *
     * @return empty when the name has no extension or when the extension is not a schematic format
     */
    public static Optional<SchematicFormat> fromFileName(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return Optional.empty();
        }
        return fromExtension(fileName.substring(dot));
    }

    /**
     * Tells if the first bytes of a file are a GZIP stream that starts with an NBT compound tag.
     *
     * @param head the first bytes of the file (at least 3 bytes, the full GZIP header is better)
     */
    public static boolean hasSchematicContent(byte[] head) {
        if (head.length < 3 || (head[0] & 0xff) != GZIP_MAGIC_1 || (head[1] & 0xff) != GZIP_MAGIC_2) {
            return false;
        }
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(head))) {
            return in.read() == NBT_COMPOUND;
        } catch (IOException e) {
            return false;
        }
    }
}
