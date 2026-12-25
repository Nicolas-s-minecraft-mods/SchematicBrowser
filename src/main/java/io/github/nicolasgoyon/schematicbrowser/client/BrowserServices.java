package io.github.nicolasgoyon.schematicbrowser.client;

import io.github.nicolasgoyon.schematicbrowser.SchematicBrowser;
import io.github.nicolasgoyon.schematicbrowser.download.AllowedHosts;
import io.github.nicolasgoyon.schematicbrowser.download.HttpTransport;
import io.github.nicolasgoyon.schematicbrowser.download.SchematicDownloader;
import io.github.nicolasgoyon.schematicbrowser.download.Transport;
import io.github.nicolasgoyon.schematicbrowser.litematica.LitematicaBridge;
import io.github.nicolasgoyon.schematicbrowser.picture.PictureFetcher;
import io.github.nicolasgoyon.schematicbrowser.source.SchematicSource;
import io.github.nicolasgoyon.schematicbrowser.source.SourceClient;
import io.github.nicolasgoyon.schematicbrowser.source.Sources;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The objects that the screen shares: the source clients with their caches, the transport and the bridge. */
public final class BrowserServices {
    private static BrowserServices instance;

    private final Map<String, SourceClient> clients = new LinkedHashMap<>();
    private final Map<String, PictureTextures> pictures = new HashMap<>();
    private final Transport transport;
    private final LitematicaBridge bridge;

    private BrowserServices(List<SchematicSource> sources, Transport transport, LitematicaBridge bridge) {
        for (SchematicSource source : sources) {
            clients.put(source.id(), new SourceClient(source, Workers.REQUESTS));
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

    /** Gives the clients of the enabled sources, in order. */
    public List<SourceClient> clients() {
        return List.copyOf(clients.values());
    }

    /** Gives the bridge to Forgematica. */
    public LitematicaBridge bridge() {
        return bridge;
    }

    /** Gives the pictures of a source. Call it on the client thread. */
    PictureTextures pictures(SchematicSource source) {
        return pictures.computeIfAbsent(source.id(),
                id -> new PictureTextures(new PictureFetcher(transport), source.allowedHosts()));
    }

    /** Makes a downloader for the hosts of a source. */
    public SchematicDownloader downloader(AllowedHosts hosts) {
        return new SchematicDownloader(transport, hosts, SchematicDownloader.DEFAULT_MAX_BYTES, Workers.DOWNLOADS);
    }
}
