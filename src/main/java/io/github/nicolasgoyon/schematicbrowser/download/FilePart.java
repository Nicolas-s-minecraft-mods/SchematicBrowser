package io.github.nicolasgoyon.schematicbrowser.download;

import java.net.URI;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A structure in the ZIP file of a pack. The mod gets only the bytes of the structure, not the full pack.
 *
 * <p>The fragment of a URI contains the data of the part: {@code <file>#part=<position>,<length>,<method>,<sha256>}.
 * Thus one URI identifies the structure for the pictures and for the downloads.
 *
 * @param position the position of the first byte in the file of the pack
 * @param length the number of bytes in the file of the pack
 * @param compressed true when the bytes have the DEFLATE compression
 * @param sha256 the SHA-256 hash of the structure, in lowercase hexadecimal
 */
public record FilePart(long position, int length, boolean compressed, String sha256) {
    private static final Pattern FRAGMENT = Pattern.compile("part=(\\d{1,12}),(\\d{1,9}),([01]),([0-9a-f]{64})");

    /** Gives the URI of the part in a file. */
    public URI in(URI file) {
        return URI.create(file + "#part=" + position + "," + length + "," + (compressed ? 1 : 0) + "," + sha256);
    }

    /** Gives the part of a URI, or empty when the URI is for a full file. */
    public static Optional<FilePart> of(URI uri) {
        String fragment = uri.getFragment();
        if (fragment == null) {
            return Optional.empty();
        }
        Matcher m = FRAGMENT.matcher(fragment);
        return m.matches()
                ? Optional.of(new FilePart(Long.parseLong(m.group(1)), Integer.parseInt(m.group(2)),
                        m.group(3).equals("1"), m.group(4)))
                : Optional.empty();
    }

    /** Gives the value of the HTTP header {@code Range} for the part. */
    public String range() {
        return "bytes=" + position + "-" + (position + length - 1);
    }
}
