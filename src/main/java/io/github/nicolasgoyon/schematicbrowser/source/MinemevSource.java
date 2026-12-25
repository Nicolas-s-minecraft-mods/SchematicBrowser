package io.github.nicolasgoyon.schematicbrowser.source;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.nicolasgoyon.schematicbrowser.download.AllowedHosts;
import io.github.nicolasgoyon.schematicbrowser.download.SchematicFormat;
import io.github.nicolasgoyon.schematicbrowser.download.Transport;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The source MineMev (https://www.minemev.com), "the Minecraft Engineers Vault".
 *
 * <p>The source uses the public API v2 of MineMev. The developer page of MineMev states that this API "is public and
 * free to use" (https://www.minemev.com/developers/). The API also gives the posts of the sites that MineMev connects:
 * RedenMC, Choculaterie and MCodex.
 *
 * <p>The id of a schematic is {@code <site>/<post id>}, for example {@code redenmc/4gt52k1071ksolotiters}.
 */
public final class MinemevSource implements SchematicSource {
    /** The id of the source. */
    public static final String ID = "minemev";

    /** The base URI of the API. */
    static final String API = "https://www.minemev.com/api/v2/";

    /** The minimum time between two requests. A request for details sends two requests. */
    static final long MIN_REQUEST_INTERVAL_MILLIS = 1000;

    private static final AllowedHosts HOSTS = AllowedHosts.of(Set.of(
            "minemev.com", "redenmc.com", "choculaterie.com", "mcodex.org"));

    /** The URI of the tree of the tags, with the number of posts of each tag. */
    static final String TAG_TREE = "https://www.minemev.com/api/tags?tree=1";

    /** The base URI of the page of a post. */
    static final String PAGE = "https://www.minemev.com/p/";

    /** The number of posts in a request for the tags of a site. */
    static final int TAG_PAGE_SIZE = 100;

    /** The maximum number of requests with posts for the tags of a site. */
    static final int TAG_PAGES = 3;

    private static final List<Site> SITES = List.of(new Site("minemev", "MineMev"), new Site("redenmc", "RedenMC"),
            new Site("choculaterie", "Choculaterie"), new Site("MCodex", "MCodex"));

    /** The site of the posts with the vendor LitematicaGen, which the API gives with the posts of RedenMC. */
    private static final Map<String, String> VENDOR_SITES = Map.of("LitematicaGen", "redenmc");

    /**
     * The tag of the buildings. MineMev names it "Decorations", but the tag also contains the houses, the bridges and
     * the towers. The mod gives it a clear name and puts it first.
     */
    static final Tag BUILDINGS = new Tag("decorations", "Buildings", Map.of("en", "Buildings", "fr", "Bâtiments"));

    private static final Map<Sort, String> SORTS = Map.of(
            Sort.NEWEST, "newest",
            Sort.POPULAR, "downloads",
            Sort.NAME, "newest");

    private final JsonFetcher fetcher;

    public MinemevSource(Transport transport) {
        this.fetcher = new JsonFetcher(transport, HOSTS, JsonFetcher.DEFAULT_MAX_BYTES);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "MineMev";
    }

    @Override
    public AllowedHosts allowedHosts() {
        return HOSTS;
    }

    @Override
    public List<Site> sites() {
        return SITES;
    }

    @Override
    public long minRequestIntervalMillis() {
        return MIN_REQUEST_INTERVAL_MILLIS;
    }

    /** {@inheritDoc} MineMev has no order by name. For {@link Sort#NAME}, the source uses the newest order. */
    @Override
    public SearchPage search(SearchQuery query) throws SourceException {
        URI uri = URI.create(searchUri(query));
        JsonObject answer = object(fetcher.get(uri));
        JsonArray posts = answer.has("posts") && answer.get("posts").isJsonArray()
                ? answer.getAsJsonArray("posts") : null;
        if (posts == null) {
            throw new SourceException(SourceException.Cause.BAD_ANSWER, "No posts in the answer: " + uri);
        }
        List<SchematicSummary> items = new ArrayList<>();
        for (JsonElement post : posts) {
            if (post.isJsonObject()) {
                summary(post.getAsJsonObject(), text(post.getAsJsonObject(), "vendor")).ifPresent(items::add);
            }
        }
        int pageCount = answer.has("total_pages") ? number(answer, "total_pages") : -1;
        return new SearchPage(items, query.page(), pageCount);
    }

    /** Makes the URI of a search. The pages of the API start at 1. */
    static String searchUri(SearchQuery query) {
        StringBuilder uri = new StringBuilder(API).append("search");
        query.site().ifPresent(site -> uri.append('/').append(encode(site)).append('/'));
        uri.append("?page=").append(query.page() + 1)
                .append("&pagesize=").append(query.pageSize())
                .append("&sort=").append(SORTS.get(query.sort()));
        if (!query.text().isEmpty()) {
            uri.append("&search=").append(encode(query.text()));
        }
        query.tag().ifPresent(tag -> uri.append("&tag=").append(encode(tag)));
        query.gameVersion().ifPresent(version -> uri.append("&versions=").append(encode(version)));
        return uri.toString();
    }

    @Override
    public SchematicDetails details(String schematicId) throws SourceException {
        int slash = schematicId.indexOf('/');
        if (slash <= 0 || slash == schematicId.length() - 1) {
            throw new SourceException(SourceException.Cause.NOT_FOUND, "Bad schematic id: " + schematicId);
        }
        String site = schematicId.substring(0, slash);
        String post = schematicId.substring(slash + 1);
        if (Set.of(".", "..").contains(site) || Set.of(".", "..").contains(post)) {
            throw new SourceException(SourceException.Cause.NOT_FOUND, "Bad schematic id: " + schematicId);
        }
        String path = encode(site) + "/" + encode(post) + "/";
        JsonObject answer = object(fetcher.get(URI.create(API + "details/" + path)));
        SchematicSummary summary = summary(answer, site).orElseThrow(
                () -> new SourceException(SourceException.Cause.BAD_ANSWER, "Bad details: " + schematicId));
        JsonElement files = fetcher.get(URI.create(API + "files/" + path));
        if (!files.isJsonArray()) {
            throw new SourceException(SourceException.Cause.BAD_ANSWER, "Bad file list: " + schematicId);
        }
        SchematicFile file = firstFile(files.getAsJsonArray()).orElseThrow(() -> new SourceException(
                SourceException.Cause.NO_FILE, "No file in a supported format: " + schematicId));
        String author = text(answer, "creators");
        SchematicSummary withAuthor = author.isEmpty() ? summary : new SchematicSummary(summary.sourceId(),
                summary.id(), summary.name(), author, summary.thumbnail(), summary.tags(), summary.site(), summary.page(),
                summary.gameVersion(), summary.downloads());
        return new SchematicDetails(withAuthor, text(answer, "description"), uris(answer, "images"),
                Optional.empty(), Map.of(), Optional.empty(), file.uri(), file.format());
    }

    private record SchematicFile(URI uri, SchematicFormat format) {
    }

    /** Gives the first file with a supported format and a valid URI. */
    private static Optional<SchematicFile> firstFile(JsonArray files) {
        for (JsonElement element : files) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject file = element.getAsJsonObject();
            Optional<SchematicFormat> format = SchematicFormat.fromExtension(text(file, "file_type"));
            Optional<URI> uri = parseUri(text(file, "file"));
            if (format.isPresent() && uri.isPresent()) {
                return Optional.of(new SchematicFile(uri.get(), format.get()));
            }
        }
        return Optional.empty();
    }

    private static Optional<SchematicSummary> summary(JsonObject post, String site) {
        String id = text(post, "uuid");
        String name = text(post, "post_name");
        if (site.isEmpty() || id.isEmpty() || name.isEmpty()) {
            return Optional.empty();
        }
        Optional<URI> thumbnail = parseUri(text(post, "thumbnail_url"));
        if (thumbnail.isEmpty()) {
            thumbnail = uris(post, "images").stream().findFirst();
        }
        List<String> versions = texts(post, "versions");
        Optional<String> version = versions.isEmpty() ? Optional.empty() : Optional.of(versions.getLast());
        long downloads = post.has("downloads") ? number(post, "downloads") : -1;
        return Optional.of(new SchematicSummary(ID, site + "/" + id, name, text(post, "User"), thumbnail,
                tags(post), siteOf(site), Optional.of(page(post, site, id)), version, downloads));
    }

    private static Optional<Site> siteOf(String vendor) {
        String id = VENDOR_SITES.getOrDefault(vendor, vendor);
        return SITES.stream().filter(site -> site.id().equals(id)).findFirst();
    }

    /** Gives the page of a post on its own site, or its page on MineMev when the API does not give the first one. */
    private static URI page(JsonObject post, String vendor, String id) {
        return parseUri(text(post, "url_redirect")).filter(HOSTS::allows)
                .orElseGet(() -> URI.create(PAGE + encode(vendor) + "/" + encode(id) + "/"));
    }

    /** Gives the tags of a post. */
    private static List<Tag> tags(JsonObject post) {
        List<Tag> result = new ArrayList<>();
        for (JsonObject tag : objects(post, "tag_details")) {
            tag(tag).filter(t -> !result.contains(t)).ifPresent(result::add);
        }
        if (result.isEmpty()) {
            for (String id : texts(post, "tags")) {
                result.add(new Tag(id, id, Map.of()));
            }
        }
        return result;
    }

    private static Optional<Tag> tag(JsonObject object) {
        String id = text(object, "name");
        if (id.isEmpty()) {
            return Optional.empty();
        }
        if (id.equals(BUILDINGS.id())) {
            return Optional.of(BUILDINGS);
        }
        Map<String, String> names = new HashMap<>();
        JsonElement translations = object.get("translations");
        if (translations != null && translations.isJsonObject()) {
            for (String language : translations.getAsJsonObject().keySet()) {
                String name = text(translations.getAsJsonObject(), language);
                if (!name.isEmpty()) {
                    names.put(language, name);
                }
            }
        }
        String name = text(object, "display_name");
        return Optional.of(new Tag(id, name.isEmpty() ? id : name, names));
    }

    /**
     * {@inheritDoc}
     *
     * <p>MineMev has no list of the tags of one site. For a site, the source reads the tags of its most downloaded
     * posts, and adds the parents of these tags.
     */
    @Override
    public List<Tag> tags(Optional<String> siteId) throws SourceException {
        JsonElement tree = fetcher.get(URI.create(TAG_TREE));
        if (!tree.isJsonArray()) {
            throw new SourceException(SourceException.Cause.BAD_ANSWER, "Bad tag tree");
        }
        Map<Tag, Integer> counts = new LinkedHashMap<>();
        Map<Tag, Tag> parents = new HashMap<>();
        readTree(tree.getAsJsonArray(), Optional.empty(), counts, parents);
        if (siteId.isPresent()) {
            counts = countTags(siteId.get(), parents);
        }
        Comparator<Map.Entry<Tag, Integer>> order =
                Comparator.comparing((Map.Entry<Tag, Integer> entry) -> !entry.getKey().equals(BUILDINGS))
                        .thenComparing(Map.Entry.<Tag, Integer>comparingByValue().reversed());
        return counts.entrySet().stream().filter(entry -> entry.getValue() > 0).sorted(order).map(Map.Entry::getKey)
                .toList();
    }

    /** Reads the tags of the tree with their number of posts. An alias is not a tag for the player. */
    private static void readTree(
            JsonArray tree, Optional<Tag> parent, Map<Tag, Integer> counts, Map<Tag, Tag> parents) {
        for (JsonObject object : objects(tree)) {
            Optional<Tag> tag = tag(object);
            boolean alias = object.has("alias_of") && !object.get("alias_of").isJsonNull();
            if (tag.isEmpty() || alias) {
                continue;
            }
            counts.putIfAbsent(tag.get(), number(object, "amount"));
            parent.ifPresent(p -> parents.putIfAbsent(tag.get(), p));
            if (object.has("children") && object.get("children").isJsonArray()) {
                readTree(object.getAsJsonArray("children"), tag, counts, parents);
            }
        }
    }

    /** Counts the tags and the parents of the tags in the most downloaded posts of a site. */
    private Map<Tag, Integer> countTags(String siteId, Map<Tag, Tag> parents) throws SourceException {
        Map<Tag, Integer> counts = new LinkedHashMap<>();
        for (int page = 1; page <= TAG_PAGES; page++) {
            JsonObject answer = object(fetcher.get(URI.create(API + "search/" + encode(siteId) + "/?page=" + page
                    + "&pagesize=" + TAG_PAGE_SIZE + "&sort=downloads")));
            for (JsonObject post : objects(answer, "posts")) {
                Set<Tag> all = new LinkedHashSet<>();
                for (Tag tag : tags(post)) {
                    // The method add gives false for a tag that is in the set, thus a loop in the tree has an end.
                    for (Tag t = tag; t != null && all.add(t); t = parents.get(t)) {
                        counts.merge(t, 1, Integer::sum);
                    }
                }
            }
            if (page >= number(answer, "total_pages")) {
                break;
            }
        }
        return counts;
    }

    private static List<JsonObject> objects(JsonObject object, String field) {
        JsonElement value = object.get(field);
        return value != null && value.isJsonArray() ? objects(value.getAsJsonArray()) : List.of();
    }

    private static List<JsonObject> objects(JsonArray array) {
        List<JsonObject> result = new ArrayList<>();
        for (JsonElement element : array) {
            if (element.isJsonObject()) {
                result.add(element.getAsJsonObject());
            }
        }
        return result;
    }

    private static JsonObject object(JsonElement element) throws SourceException {
        if (!element.isJsonObject()) {
            throw new SourceException(SourceException.Cause.BAD_ANSWER, "The answer is not a JSON object");
        }
        return element.getAsJsonObject();
    }

    /** Gives a text field, or an empty text when the field is missing, null or not a text. */
    private static String text(JsonObject object, String field) {
        JsonElement value = object.get(field);
        return value != null && value.isJsonPrimitive() ? value.getAsString().strip() : "";
    }

    private static int number(JsonObject object, String field) {
        JsonElement value = object.get(field);
        try {
            return value != null && value.isJsonPrimitive() ? value.getAsInt() : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static List<String> texts(JsonObject object, String field) {
        JsonElement value = object.get(field);
        List<String> result = new ArrayList<>();
        if (value != null && value.isJsonArray()) {
            for (JsonElement item : value.getAsJsonArray()) {
                if (item.isJsonPrimitive() && !item.getAsString().isBlank()) {
                    result.add(item.getAsString().strip());
                }
            }
        }
        return result;
    }

    private static List<URI> uris(JsonObject object, String field) {
        List<URI> result = new ArrayList<>();
        for (String text : texts(object, field)) {
            parseUri(text).ifPresent(result::add);
        }
        return result;
    }

    /**
     * Parses a URI from the API. Some URIs have characters that are not valid in a URI, for example spaces. The
     * method encodes these characters. It keeps the existing escapes ({@code %xx}).
     *
     * @return empty when the text is empty or is not a valid HTTPS URI
     */
    static Optional<URI> parseUri(String text) {
        if (text.isEmpty()) {
            return Optional.empty();
        }
        StringBuilder clean = new StringBuilder();
        for (byte b : text.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 0xff;
            if (c <= 0x20 || c >= 0x7f || "\"<>[]{}|\\^`".indexOf(c) >= 0) {
                clean.append('%').append(String.format(Locale.ROOT, "%02X", c));
            } else {
                clean.append((char) c);
            }
        }
        try {
            URI uri = new URI(clean.toString());
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    ? Optional.of(uri) : Optional.empty();
        } catch (java.net.URISyntaxException e) {
            return Optional.empty();
        }
    }

    /** Encodes a text for a query value or a path segment: all characters except letters, digits, '-', '.', '_'. */
    static String encode(String text) {
        StringBuilder result = new StringBuilder();
        for (byte b : text.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 0xff;
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-' || c == '.'
                    || c == '_') {
                result.append((char) c);
            } else {
                result.append('%').append(String.format(Locale.ROOT, "%02X", c));
            }
        }
        return result.toString();
    }
}
