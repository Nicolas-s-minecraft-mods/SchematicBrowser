package io.github.nicolasgoyon.schematicbrowser.source;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A tag of the schematics.
 *
 * @param id the id of the tag for a search
 * @param name the name when the source has no translation
 * @param names the translations, by language code of two letters, for example {@code fr}
 */
public record Tag(String id, String name, Map<String, String> names) {
    public Tag {
        names = Map.copyOf(names);
    }

    /** Gives the name in a language of the game, for example {@code fr_fr}. */
    public String name(String language) {
        int end = language.indexOf('_');
        String code = end < 0 ? language : language.substring(0, end);
        return names.getOrDefault(code.toLowerCase(Locale.ROOT), name);
    }

    /** Gives the tags with a text in their id or in their name. An empty text gives all the tags. */
    public static List<Tag> find(List<Tag> tags, String text, String language) {
        String wanted = text.strip().toLowerCase(Locale.ROOT);
        return tags.stream()
                .filter(tag -> tag.id().toLowerCase(Locale.ROOT).contains(wanted)
                        || tag.name(language).toLowerCase(Locale.ROOT).contains(wanted))
                .toList();
    }
}
