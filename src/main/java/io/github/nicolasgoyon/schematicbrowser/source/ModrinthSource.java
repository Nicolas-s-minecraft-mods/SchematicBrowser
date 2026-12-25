package io.github.nicolasgoyon.schematicbrowser.source;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.github.nicolasgoyon.schematicbrowser.download.AllowedHosts;
import io.github.nicolasgoyon.schematicbrowser.download.FilePart;
import io.github.nicolasgoyon.schematicbrowser.download.SchematicFormat;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The buildings in the packs of Modrinth that have an open license.
 *
 * <p>The mod contains an index of the buildings, which {@code scripts/modrinth_index.py} makes. A search reads this
 * index and sends no request. The picture and the file of a building are a {@link FilePart} of the pack on Modrinth.
 *
 * <p>The id of a schematic is {@code <pack>/<start of the hash>}, for example {@code ribbits/0a1b2c3d4e5f}.
 */
public final class ModrinthSource implements SchematicSource {
    /** The id of the source. */
    public static final String ID = "modrinth";

    /** The site of the source. */
    static final Site SITE = new Site(ID, "Modrinth");

    private static final String INDEX = "/assets/schematicbrowser/modrinth.json";
    private static final AllowedHosts HOSTS = AllowedHosts.of(Set.of("modrinth.com"));
    private static final int HASH_LENGTH = 12;

    /** The tags, by id. The ids are the ids of MineMev, when MineMev has the tag. */
    private static final List<Tag> TAGS = List.of(
            MinemevSource.BUILDINGS,
            tag("houses", "Houses", "Maisons"),
            tag("towers", "Towers", "Tours"),
            tag("castles", "Castles", "Châteaux"),
            tag("churches", "Churches", "Églises"),
            tag("farms", "Farms and mills", "Fermes et moulins"),
            tag("shops", "Shops and workshops", "Boutiques et ateliers"),
            tag("bridges", "Bridges", "Ponts"),
            tag("ships", "Ships", "Bateaux"));

    private final Reader index;
    private List<Building> buildings;

    /**
     * A building of the index.
     *
     * @param downloads the number of downloads of the pack. The source does not show it: it is not the number of the
     *     building.
     * @param rank the number of the building in its pack, from 0
     * @param words the text that a search reads, in lowercase
     */
    private record Building(SchematicDetails details, long downloads, String date, int rank, String words) {
        String name() {
            return details.summary().name();
        }

        boolean matches(List<String> wanted) {
            return wanted.stream().allMatch(words::contains);
        }

        boolean hasTag(String id) {
            return details.summary().tags().stream().anyMatch(tag -> tag.id().equals(id));
        }
    }

    /** Makes the source with the index of the mod. */
    public ModrinthSource() {
        this(open());
    }

    /** Makes the source with an index. The first request reads it. */
    ModrinthSource(Reader index) {
        this.index = index;
    }

    private static Reader open() {
        InputStream in = ModrinthSource.class.getResourceAsStream(INDEX);
        return new InputStreamReader(in == null ? InputStream.nullInputStream() : in, StandardCharsets.UTF_8);
    }

    private static Tag tag(String id, String english, String french) {
        return new Tag(id, english, Map.of("en", english, "fr", french));
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return SITE.name();
    }

    @Override
    public AllowedHosts allowedHosts() {
        return HOSTS;
    }

    @Override
    public List<Site> sites() {
        return List.of(SITE);
    }

    /** {@inheritDoc} Modrinth allows 300 requests in one minute. */
    @Override
    public long minRequestIntervalMillis() {
        return 250;
    }

    /**
     * {@inheritDoc}
     *
     * <p>The buildings with the text in their name are first. Then the order takes one building of each pack in turn,
     * so that a large pack does not fill the first pages.
     */
    @Override
    public SearchPage search(SearchQuery query) throws SourceException {
        List<String> wanted = List.of(query.text().toLowerCase(Locale.ROOT).split("\\s+"));
        Comparator<Building> byName = Comparator.comparing(Building::name, String.CASE_INSENSITIVE_ORDER);
        Comparator<Building> inName = Comparator.comparing(
                b -> !wanted.stream().allMatch(b.name().toLowerCase(Locale.ROOT)::contains));
        Comparator<Building> order = switch (query.sort()) {
            case NAME -> byName;
            case NEWEST -> inName.thenComparingInt(Building::rank)
                    .thenComparing(Building::date, Comparator.reverseOrder());
            case POPULAR -> inName.thenComparingInt(Building::rank)
                    .thenComparing(
                            Comparator.<Building>comparingLong(Building::downloads).reversed());
        };
        List<SchematicSummary> found = buildings().stream()
                .filter(b -> b.matches(wanted) && query.tag().map(b::hasTag).orElse(true))
                .sorted(order.thenComparing(byName))
                .map(b -> b.details().summary())
                .toList();
        int size = query.pageSize();
        int from = (int) Math.min(found.size(), (long) query.page() * size);
        int to = Math.min(found.size(), from + size);
        return new SearchPage(found.subList(from, to), query.page(), Math.ceilDiv(found.size(), size));
    }

    @Override
    public List<Tag> tags(Optional<String> siteId) {
        return TAGS;
    }

    @Override
    public SchematicDetails details(String schematicId) throws SourceException {
        return buildings().stream()
                .map(Building::details)
                .filter(d -> d.summary().id().equals(schematicId))
                .findFirst()
                .orElseThrow(() -> new SourceException(
                        SourceException.Cause.NOT_FOUND, "Bad schematic id: " + schematicId));
    }

    private synchronized List<Building> buildings() throws SourceException {
        if (buildings == null) {
            try (index) {
                buildings = read(JsonParser.parseReader(index).getAsJsonObject());
            } catch (IOException | JsonParseException | IllegalStateException e) {
                throw new SourceException(SourceException.Cause.BAD_ANSWER, "Bad index of Modrinth", e);
            }
        }
        return buildings;
    }

    private static List<Building> read(JsonObject index) {
        Map<String, Tag> tags = TAGS.stream().collect(Collectors.toMap(Tag::id, t -> t));
        List<Building> result = new ArrayList<>();
        for (JsonElement element : index.getAsJsonArray("packs")) {
            JsonObject pack = element.getAsJsonObject();
            Map<String, Integer> ranks = new HashMap<>();
            for (JsonElement row : pack.getAsJsonArray("buildings")) {
                JsonArray b = row.getAsJsonArray();
                Tag tag = tags.get(b.get(1).getAsString());
                // Each tag has its own ranks: a filter by tag also takes one building of each pack in turn.
                int rank = ranks.merge(tag.id(), 1, Integer::sum) - 1;
                result.add(building(pack, b, tag, rank));
            }
        }
        return List.copyOf(result);
    }

    /** Reads a row of the index: name, tag, size x, y, z, position, length, compressed, hash. */
    private static Building building(JsonObject pack, JsonArray row, Tag tag, int rank) {
        String slug = pack.get("slug").getAsString();
        String title = pack.get("title").getAsString();
        String author = pack.get("author").getAsString();
        String name = row.get(0).getAsString();
        String hash = row.get(8).getAsString();
        URI file = new FilePart(row.get(5).getAsLong(), row.get(6).getAsInt(), row.get(7).getAsBoolean(), hash)
                .in(URI.create(pack.get("url").getAsString()));
        SchematicSummary summary = new SchematicSummary(ID, slug + "/" + hash.substring(0, HASH_LENGTH), name, author,
                Optional.of(file), List.of(MinemevSource.BUILDINGS, tag), Optional.of(SITE),
                Optional.of(URI.create("https://modrinth.com/project/" + slug)), Optional.empty(), -1);
        SchematicDetails details = new SchematicDetails(summary, "Pack: " + title, List.of(file),
                Optional.of(new SchematicDetails.Size(
                        row.get(2).getAsInt(), row.get(3).getAsInt(), row.get(4).getAsInt())),
                Map.of(), Optional.of(pack.get("license").getAsString()), file, SchematicFormat.NBT);
        String words = String.join(" ", name, title, author, tag.name(), String.join(" ", tag.names().values()));
        return new Building(details, pack.get("downloads").getAsLong(), pack.get("date").getAsString(), rank, words.toLowerCase(Locale.ROOT));
    }
}
