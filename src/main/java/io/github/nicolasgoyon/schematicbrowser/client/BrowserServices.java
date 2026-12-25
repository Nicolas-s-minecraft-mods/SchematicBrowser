package io.github.nicolasgoyon.schematicbrowser.client;

import io.github.nicolasgoyon.schematicbrowser.SchematicBrowser;
import io.github.nicolasgoyon.schematicbrowser.building.Building;
import io.github.nicolasgoyon.schematicbrowser.download.AllowedHosts;
import io.github.nicolasgoyon.schematicbrowser.download.HttpTransport;
import io.github.nicolasgoyon.schematicbrowser.download.SchematicDownloader;
import io.github.nicolasgoyon.schematicbrowser.download.Transport;
import io.github.nicolasgoyon.schematicbrowser.litematica.LitematicaBridge;
import io.github.nicolasgoyon.schematicbrowser.source.CombinedSource;
import io.github.nicolasgoyon.schematicbrowser.source.SchematicSource;
import io.github.nicolasgoyon.schematicbrowser.source.SourceClient;
import io.github.nicolasgoyon.schematicbrowser.source.Sources;
import java.util.List;
import java.util.Optional;
import net.minecraft.util.datafix.DataFixers;

/** The objects that the screen shares: the source clients with their caches, the transport and the bridge. */
public final class BrowserServices {
    private static BrowserServices instance;

    private final Optional<SourceClient> client;
    private Optional<PictureTextures> pictures = Optional.empty();
    private final Transport transport;
    private final LitematicaBridge bridge;

    private BrowserServices(List<SchematicSource> sources, Transport transport, LitematicaBridge bridge) {
        if (!sources.isEmpty()) {
            client = Optional.of(new SourceClient(new CombinedSource(sources), Workers.REQUESTS));
        } else {
            client = Optional.empty();
        }
        this.transport = transport;
        this.bridge = bridge;
    }

    /** Gives the services. The first call makes them. Call it on the client thread. */
    public static BrowserServices get() {
        if (instance == null) {
            String userAgent = "SchematicBrowser/" + SchematicBrowser.version()
                    + " (+https://github.com/Nicolas-s-minecraft-mods/SchematicBrowser)";
            HttpTransport transport = new HttpTransport(userAgent);
            instance = new BrowserServices(Sources.enabled(transport), transport, LitematicaBridge.create());
        }
        return instance;
    }

    /** Gives the client of all the enabled sources, or empty when no source is enabled. */
    public Optional<SourceClient> client() {
        return client;
    }

    /** Gives the bridge to Forgematica. */
    public LitematicaBridge bridge() {
        return bridge;
    }

    /** Gives the pictures of the enabled sources. Call it on the client thread. */
    Optional<PictureTextures> pictures() {
        if (pictures.isEmpty()) {
            pictures = client.map(c -> new PictureTextures(
                    new PictureLoader(transport, c.source().allowedHosts())));
        }
        return pictures;
    }

    /** Makes a downloader for the hosts of a source. */
    public SchematicDownloader downloader(AllowedHosts hosts) {
        return new SchematicDownloader(transport, hosts, SchematicDownloader.DEFAULT_MAX_BYTES,
                data -> Building.read(data, DataFixers.getDataFixer()).toBytes(), Workers.DOWNLOADS);
    }
}
