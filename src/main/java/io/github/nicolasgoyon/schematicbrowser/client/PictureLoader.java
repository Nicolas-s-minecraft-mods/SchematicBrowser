package io.github.nicolasgoyon.schematicbrowser.client;

import io.github.nicolasgoyon.schematicbrowser.building.Building;
import io.github.nicolasgoyon.schematicbrowser.building.BuildingPainter;
import io.github.nicolasgoyon.schematicbrowser.download.AllowedHosts;
import io.github.nicolasgoyon.schematicbrowser.download.DownloadException;
import io.github.nicolasgoyon.schematicbrowser.download.FilePart;
import io.github.nicolasgoyon.schematicbrowser.download.PartFetcher;
import io.github.nicolasgoyon.schematicbrowser.download.Transport;
import io.github.nicolasgoyon.schematicbrowser.picture.Picture;
import io.github.nicolasgoyon.schematicbrowser.picture.PictureDecoder;
import io.github.nicolasgoyon.schematicbrowser.picture.PictureFetcher;
import java.io.IOException;
import java.net.URI;
import net.minecraft.util.datafix.DataFixers;

/**
 * Loads a picture on a worker thread. The URI of a picture gives a picture file. The URI of a structure gives a
 * picture that the mod draws.
 */
final class PictureLoader {
    /** The mod draws a building with more pixels, then makes the picture smaller. Thus the edges are smooth. */
    private static final int DRAW_SCALE = 2;

    private final PictureFetcher fetcher;
    private final PartFetcher partFetcher;
    private final AllowedHosts hosts;
    private final BuildingPainter painter = new BuildingPainter(BlockSurfaces::of);

    PictureLoader(Transport transport, AllowedHosts hosts) {
        this.fetcher = new PictureFetcher(transport);
        this.partFetcher = new PartFetcher(transport);
        this.hosts = hosts;
    }

    Picture load(URI uri, int maxWidth, int maxHeight) throws IOException, InterruptedException {
        if (FilePart.of(uri).isEmpty()) {
            return PictureDecoder.decode(fetcher.get(uri, hosts), maxWidth, maxHeight);
        }
        byte[] data;
        try {
            data = partFetcher.get(uri, hosts);
        } catch (DownloadException e) {
            throw new IOException(e);
        }
        Building building = Building.read(data, DataFixers.getDataFixer());
        return painter.paint(building, maxWidth * DRAW_SCALE, maxHeight * DRAW_SCALE).shrinkTo(maxWidth, maxHeight);
    }
}
