package io.github.nicolasgoyon.schematicbrowser.download;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

/**
 * Makes safe file names from the names that a source gives.
 *
 * <p>A safe name has only ASCII letters, digits, '-' and '_'. It has no path separator and no dot. It is not a
 * reserved name of Windows. Its length is {@value #MAX_LENGTH} characters or less.
 */
public final class SafeFileNames {
    /** The maximum length of a name, with no extension. */
    public static final int MAX_LENGTH = 64;

    /** The name when the source name gives no character that is safe. */
    public static final String FALLBACK = "schematic";

    private static final Set<String> WINDOWS_RESERVED = Set.of(
            "con", "prn", "aux", "nul", "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9",
            "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9");

    private SafeFileNames() {
    }

    /**
     * Makes a safe name from a name of a source.
     *
     * <p>The method removes the accents. It replaces each other character that is not safe with '_'. It removes the
     * '_' at the start and at the end.
     */
    public static String baseName(String sourceName) {
        String plain = Normalizer.normalize(sourceName, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        StringBuilder out = new StringBuilder();
        boolean lastUnderscore = false;
        for (int i = 0; i < plain.length() && out.length() < MAX_LENGTH; i++) {
            char c = plain.charAt(i);
            boolean safe = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-';
            if (safe) {
                out.append(c);
                lastUnderscore = false;
            } else if (!lastUnderscore) {
                out.append('_');
                lastUnderscore = true;
            }
        }
        String name = trimUnderscores(out.toString());
        if (name.isEmpty()) {
            return FALLBACK;
        }
        if (WINDOWS_RESERVED.contains(name.toLowerCase(Locale.ROOT))) {
            return name + "_";
        }
        return name;
    }

    /** Makes a safe file name, with the extension of the format. */
    public static String fileName(String sourceName, SchematicFormat format) {
        return baseName(sourceName) + "." + format.extension();
    }

    /**
     * Tells if a folder name is a safe source id: 1 to 32 characters, lowercase ASCII letters, digits, '-' and '_'.
     */
    public static boolean isSafeSourceId(String sourceId) {
        return sourceId.matches("[a-z0-9_-]{1,32}");
    }

    private static String trimUnderscores(String name) {
        int start = 0;
        int end = name.length();
        while (start < end && name.charAt(start) == '_') {
            start++;
        }
        while (end > start && name.charAt(end - 1) == '_') {
            end--;
        }
        return name.substring(start, end);
    }
}
