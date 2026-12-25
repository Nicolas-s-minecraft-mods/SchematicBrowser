package io.github.nicolasgoyon.schematicbrowser.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import io.github.nicolasgoyon.schematicbrowser.SchematicBrowser;
import io.github.nicolasgoyon.schematicbrowser.download.AllowedHosts;
import io.github.nicolasgoyon.schematicbrowser.picture.Picture;
import io.github.nicolasgoyon.schematicbrowser.picture.PictureCache;
import io.github.nicolasgoyon.schematicbrowser.picture.PictureDecoder;
import io.github.nicolasgoyon.schematicbrowser.picture.PictureFetcher;
import java.io.IOException;
import java.net.URI;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * The pictures of one source, as textures of the game.
 *
 * <p>Each picture has two textures: a large one for the details and a small one for the list. A worker thread gets
 * and decodes the picture. The client thread makes the textures.
 */
final class PictureTextures {
    private static final int CAPACITY = 64;
    private static final int LARGE_WIDTH = 640;
    private static final int LARGE_HEIGHT = 360;
    private static final int SMALL_WIDTH = 144;
    private static final int SMALL_HEIGHT = 81;
    private static final int BACKGROUND = 0xFF202020;
    private static final int GRAY = 0xFFA0A0A0;
    private static final int WHITE = 0xFFFFFFFF;

    private final PictureCache<Decoded, Textures> cache;
    private int count;

    private record Decoded(Picture large, Picture small) {
    }

    private record Texture(Identifier id, int width, int height) {
    }

    private record Textures(Texture large, Texture small) {
    }

    PictureTextures(PictureFetcher fetcher, AllowedHosts hosts) {
        Minecraft minecraft = Minecraft.getInstance();
        this.cache = new PictureCache<>(CAPACITY,
                uri -> CompletableFuture.supplyAsync(() -> load(fetcher, hosts, uri), Workers.PICTURES),
                decoded -> new Textures(register(decoded.large()), register(decoded.small())),
                textures -> {
                    minecraft.getTextureManager().release(textures.large().id());
                    minecraft.getTextureManager().release(textures.small().id());
                },
                minecraft);
    }

    private static Decoded load(PictureFetcher fetcher, AllowedHosts hosts, URI uri) {
        try {
            Picture large = PictureDecoder.decode(fetcher.get(uri, hosts), LARGE_WIDTH, LARGE_HEIGHT);
            return new Decoded(large, large.shrinkTo(SMALL_WIDTH, SMALL_HEIGHT));
        } catch (IOException e) {
            throw new CompletionException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CompletionException(e);
        }
    }

    private Texture register(Picture picture) {
        NativeImage image = new NativeImage(picture.width(), picture.height(), false);
        for (int y = 0; y < picture.height(); y++) {
            for (int x = 0; x < picture.width(); x++) {
                image.setPixel(x, y, picture.argb(x, y));
            }
        }
        Identifier id = Identifier.fromNamespaceAndPath(SchematicBrowser.MOD_ID, "picture/" + count++);
        Minecraft.getInstance().getTextureManager().register(id, new SmoothTexture(id, image));
        return new Texture(id, picture.width(), picture.height());
    }

    /** A texture with a linear filter: the size on the screen is not the size of the picture. */
    private static final class SmoothTexture extends DynamicTexture {
        SmoothTexture(Identifier id, NativeImage image) {
            super(id::toString, image);
            sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }
    }

    /** Tries the failed pictures again at their next use. */
    void forgetFailures() {
        cache.forgetFailures();
    }

    /** Draws the small picture in an area of the list. An empty background shows a picture that is not ready. */
    void drawSmall(GuiGraphicsExtractor graphics, URI uri, BrowserLayout.Rect area) {
        background(graphics, area);
        cache.get(uri).picture().ifPresent(textures -> draw(graphics, textures.small(), area));
    }

    /** Draws the large picture in an area of the details. A text shows the loading and the failure. */
    void drawLarge(GuiGraphicsExtractor graphics, URI uri, BrowserLayout.Rect area) {
        background(graphics, area);
        PictureCache.Entry<Textures> entry = cache.get(uri);
        entry.picture().ifPresent(textures -> draw(graphics, textures.large(), area));
        if (entry.state() != PictureCache.State.READY) {
            Component text = Component.translatable(entry.state() == PictureCache.State.LOADING
                    ? "schematicbrowser.screen.loading"
                    : "schematicbrowser.screen.picture_failed");
            graphics.centeredText(Minecraft.getInstance().font, text, area.x() + area.width() / 2,
                    area.y() + area.height() / 2 - 4, GRAY);
        }
    }

    static void background(GuiGraphicsExtractor graphics, BrowserLayout.Rect area) {
        graphics.fill(area.x(), area.y(), area.right(), area.bottom(), BACKGROUND);
    }

    private static void draw(GuiGraphicsExtractor graphics, Texture texture, BrowserLayout.Rect area) {
        BrowserLayout.Rect r = area.fit(texture.width(), texture.height());
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture.id(), r.x(), r.y(), 0, 0, r.width(), r.height(),
                texture.width(), texture.height(), texture.width(), texture.height(), WHITE);
    }
}
