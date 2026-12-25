package io.github.nicolasgoyon.schematicbrowser.client;

import io.github.nicolasgoyon.schematicbrowser.client.BrowserLayout.Widget;
import io.github.nicolasgoyon.schematicbrowser.download.DownloadError;
import io.github.nicolasgoyon.schematicbrowser.download.DownloadException;
import io.github.nicolasgoyon.schematicbrowser.download.DownloadRequest;
import io.github.nicolasgoyon.schematicbrowser.download.ExistingFile;
import io.github.nicolasgoyon.schematicbrowser.source.SchematicDetails;
import io.github.nicolasgoyon.schematicbrowser.source.SchematicSummary;
import io.github.nicolasgoyon.schematicbrowser.source.SearchQuery;
import io.github.nicolasgoyon.schematicbrowser.source.Sort;
import io.github.nicolasgoyon.schematicbrowser.source.SourceClient;
import io.github.nicolasgoyon.schematicbrowser.source.SourceException;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The browser screen: a search field, the filters, the list of results, the details of the selected schematic, and
 * the buttons to download the file and to load it in Forgematica.
 *
 * <p>The requests run on the worker threads. Their results come back to the client thread with
 * {@code Minecraft.execute}.
 */
public final class BrowserScreen extends Screen {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFA0A0A0;
    private static final int RED = 0xFFFF5555;
    private static final int SHADE = 0xC0000000;

    @Nullable
    private final Screen parent;
    private final BrowserServices services;
    private final Optional<SourceClient> client;
    private final Optional<PictureTextures> pictures;
    private final BrowserState state;
    private String category = "";
    private Sort sort = Sort.POPULAR;

    private BrowserLayout layout;
    private EditBox searchBox;
    private ResultList list;
    private Button previous;
    private Button next;
    private Button download;
    private Button place;
    private Button keepBoth;
    private Button replace;

    public BrowserScreen(@Nullable Screen parent) {
        super(Component.translatable("schematicbrowser.screen.title"));
        this.parent = parent;
        this.services = BrowserServices.get();
        List<SourceClient> clients = services.clients();
        this.client = clients.isEmpty() ? Optional.empty() : Optional.of(clients.get(0));
        this.pictures = client.map(c -> services.pictures(c.source()));
        this.state = new BrowserState(client.isPresent());
    }

    @Override
    protected void init() {
        List<String> categories = new ArrayList<>();
        categories.add("");
        client.ifPresent(c -> categories.addAll(c.source().categories()));
        BrowserLayout layout = BrowserLayout.of(width, height, widget -> textWidth(widget, categories));
        this.layout = layout;

        String text = searchBox == null ? "" : searchBox.getValue();
        BrowserLayout.Rect box = layout.widget(Widget.SEARCH_BOX);
        searchBox = new EditBox(font, box.x(), box.y(), box.width(), box.height(),
                Component.translatable("schematicbrowser.screen.search"));
        searchBox.setHint(Component.translatable("schematicbrowser.screen.search_hint"));
        searchBox.setValue(text);
        addRenderableWidget(searchBox);
        addRenderableWidget(bounds(Button.builder(Component.translatable("schematicbrowser.screen.search"),
                b -> search(0)), layout.widget(Widget.SEARCH)));

        BrowserLayout.Rect sortRect = layout.widget(Widget.SORT);
        addRenderableWidget(CycleButton.<Sort>builder(s -> Component.translatable(s.translationKey()), sort)
                .withValues(Sort.values())
                .create(sortRect.x(), sortRect.y(), sortRect.width(), sortRect.height(),
                        Component.translatable("schematicbrowser.screen.sort"),
                        (button, value) -> {
                            sort = value;
                            search(0);
                        }));
        BrowserLayout.Rect categoryRect = layout.widget(Widget.CATEGORY);
        addRenderableWidget(CycleButton.<String>builder(
                BrowserScreen::categoryName, categories.contains(category) ? category : "")
                .withValues(categories)
                .create(categoryRect.x(), categoryRect.y(), categoryRect.width(), categoryRect.height(),
                        Component.translatable("schematicbrowser.screen.category"),
                        (button, value) -> {
                            category = value;
                            search(0);
                        }));

        BrowserLayout.Rect listRect = layout.widget(Widget.LIST);
        list = new ResultList(minecraft, listRect.x(), listRect.y(), listRect.width(), listRect.height(),
                pictures, this::select);
        list.show(state.page().items());
        addRenderableWidget(list);

        previous = addRenderableWidget(bounds(Button.builder(
                Component.translatable("schematicbrowser.screen.previous"),
                b -> search(state.query().page() - 1)), layout.widget(Widget.PREVIOUS)));
        next = addRenderableWidget(bounds(Button.builder(Component.translatable("schematicbrowser.screen.next"),
                b -> search(state.query().page() + 1)), layout.widget(Widget.NEXT)));
        download = addRenderableWidget(bounds(Button.builder(
                Component.translatable("schematicbrowser.screen.download"),
                b -> download(ExistingFile.STOP)), layout.widget(Widget.DOWNLOAD)));
        place = addRenderableWidget(bounds(Button.builder(Component.translatable("schematicbrowser.screen.place"),
                b -> place()), layout.widget(Widget.PLACE)));
        keepBoth = addRenderableWidget(bounds(Button.builder(
                Component.translatable("schematicbrowser.screen.keep_both"),
                b -> download(ExistingFile.KEEP_BOTH)), layout.widget(Widget.KEEP_BOTH)));
        replace = addRenderableWidget(bounds(Button.builder(
                Component.translatable("schematicbrowser.screen.replace"),
                b -> download(ExistingFile.REPLACE)), layout.widget(Widget.REPLACE)));
        addRenderableWidget(bounds(Button.builder(CommonComponents.GUI_DONE, b -> onClose()),
                layout.widget(Widget.DONE)));
        setInitialFocus(searchBox);
        updateButtons();
        if (state.hasSource() && state.page().items().isEmpty() && !state.searching()) {
            search(0);
        }
    }

    private static Button bounds(Button.Builder builder, BrowserLayout.Rect rect) {
        return builder.bounds(rect.x(), rect.y(), rect.width(), rect.height()).build();
    }

    /** The width of the widest text of a widget, for the layout. */
    private int textWidth(Widget widget, List<String> categories) {
        return switch (widget) {
            case SEARCH_BOX, LIST -> 0;
            case SEARCH -> font.width(Component.translatable("schematicbrowser.screen.search"));
            case SORT -> {
                int widest = 0;
                for (Sort value : Sort.values()) {
                    widest = Math.max(widest, font.width(CommonComponents.optionNameValue(
                            Component.translatable("schematicbrowser.screen.sort"),
                            Component.translatable(value.translationKey()))));
                }
                yield widest;
            }
            case CATEGORY -> {
                int widest = 0;
                for (String value : categories) {
                    widest = Math.max(widest, font.width(CommonComponents.optionNameValue(
                            Component.translatable("schematicbrowser.screen.category"), categoryName(value))));
                }
                yield widest;
            }
            case PREVIOUS -> font.width(Component.translatable("schematicbrowser.screen.previous"));
            case NEXT -> font.width(Component.translatable("schematicbrowser.screen.next"));
            case DOWNLOAD -> font.width(Component.translatable("schematicbrowser.screen.download"));
            case PLACE -> font.width(Component.translatable("schematicbrowser.screen.place"));
            case KEEP_BOTH -> font.width(Component.translatable("schematicbrowser.screen.keep_both"));
            case REPLACE -> font.width(Component.translatable("schematicbrowser.screen.replace"));
            case DONE -> font.width(CommonComponents.GUI_DONE);
        };
    }

    private static Component categoryName(String category) {
        return category.isEmpty()
                ? Component.translatable("schematicbrowser.screen.all_categories")
                : Component.literal(category);
    }

    private void updateButtons() {
        previous.active = state.hasPrevious();
        next.active = state.hasNext();
        download.active = state.canDownload();
        place.active = state.canPlace() && minecraft != null && minecraft.player != null;
        keepBoth.visible = state.conflict();
        replace.visible = state.conflict();
    }

    private void search(int page) {
        if (client.isEmpty() || page < 0) {
            return;
        }
        SearchQuery query = new SearchQuery(searchBox.getValue(),
                category.isEmpty() ? Optional.empty() : Optional.of(category), Optional.empty(), sort, page,
                SearchQuery.DEFAULT_PAGE_SIZE);
        int ticket = state.beginSearch(query);
        list.show(List.of());
        pictures.ifPresent(PictureTextures::forgetFailures);
        onClientThread(client.get().search(query), result -> {
            state.searchDone(ticket, result);
            list.show(result.items());
        }, error -> state.searchFailed(ticket, sourceCause(error)));
        updateButtons();
    }

    private void select(SchematicSummary summary) {
        if (client.isEmpty()) {
            return;
        }
        int ticket = state.select(summary);
        onClientThread(client.get().details(summary.id()), result -> state.detailsDone(ticket, result),
                error -> state.detailsFailed(ticket, sourceCause(error)));
        updateButtons();
    }

    private void download(ExistingFile existing) {
        if (client.isEmpty() || state.details().isEmpty() || state.downloading()) {
            return;
        }
        SchematicDetails details = state.details().get();
        Path root = services.bridge().schematicsRoot(minecraft.gameDirectory.toPath());
        DownloadRequest request = new DownloadRequest(details.download(), client.get().source().id(),
                details.summary().name(), details.format(), root, existing);
        state.beginDownload();
        var downloader = services.downloader(client.get().source().allowedHosts());
        CompletableFuture<Path> future = downloader.download(request,
                (done, total) -> minecraft.execute(() -> state.progress(done, total)));
        onClientThread(future, state::downloadDone, error -> state.downloadFailed(downloadError(error)));
        updateButtons();
    }

    private void place() {
        if (minecraft.player == null || state.downloaded().isEmpty()) {
            return;
        }
        state.placed(services.bridge().place(state.downloaded().get(), minecraft.player.blockPosition()));
        updateButtons();
    }

    private <T> void onClientThread(CompletableFuture<T> future, Consumer<T> onResult, Consumer<Throwable> onError) {
        var _ = future.whenComplete((result, error) -> minecraft.execute(() -> {
            if (error == null) {
                onResult.accept(result);
            } else {
                onError.accept(error instanceof CompletionException && error.getCause() != null
                        ? error.getCause()
                        : error);
            }
            updateButtons();
        }));
    }

    private static SourceException.Cause sourceCause(Throwable error) {
        return error instanceof SourceException e ? e.reason() : SourceException.Cause.NETWORK;
    }

    private static DownloadError downloadError(Throwable error) {
        return error instanceof DownloadException e ? e.error() : DownloadError.NETWORK;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (searchBox.isFocused() && event.isConfirmation()) {
            search(0);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (state.pictures().size() > 1
                && layout.picture().filter(area -> area.contains(event.x(), event.y())).isPresent()) {
            state.nextPicture();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Draws the current picture and, for more than one picture, its number at the bottom right. */
    private void renderPicture(GuiGraphicsExtractor graphics, BrowserLayout.Rect area) {
        List<URI> uris = state.pictures();
        int index = state.pictureIndex();
        pictures.ifPresent(p -> p.drawLarge(graphics, uris.get(index), area));
        if (uris.size() > 1) {
            Component number = Component.translatable("schematicbrowser.screen.picture_number", index + 1, uris.size());
            int x = area.right() - font.width(number) - 3;
            int y = area.bottom() - BrowserLayout.LINE;
            graphics.fill(x - 3, y - 2, area.right(), area.bottom(), SHADE);
            graphics.text(font, number, x, y, WHITE);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 8, WHITE);
        renderDetails(graphics);
        renderStatus(graphics);
    }

    private void renderDetails(GuiGraphicsExtractor graphics) {
        boolean hasPicture = !state.pictures().isEmpty();
        if (hasPicture) {
            layout.picture().ifPresent(area -> renderPicture(graphics, area));
        }
        BrowserLayout.Rect area = hasPicture ? layout.textBelowPicture() : layout.details();
        int x = area.x();
        int y = area.y();
        int w = area.width();
        int bottom = area.bottom() - BrowserLayout.LINE;
        if (state.loadingDetails()) {
            graphics.text(font, Component.translatable("schematicbrowser.screen.loading"), x, y, GRAY);
            return;
        }
        if (state.details().isEmpty()) {
            if (state.hasSource() && !state.page().items().isEmpty()) {
                graphics.text(font, Component.translatable("schematicbrowser.screen.select"), x, y, GRAY);
            }
            return;
        }
        SchematicDetails d = state.details().get();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("schematicbrowser.screen.by", d.summary().author()));
        d.size().ifPresent(s -> lines.add(Component.translatable("schematicbrowser.screen.size", s.x(), s.y(), s.z())));
        d.summary().gameVersion().ifPresent(v -> lines.add(Component.translatable("schematicbrowser.screen.version", v)));
        if (d.summary().downloads() >= 0) {
            lines.add(Component.translatable("schematicbrowser.screen.downloads", d.summary().downloads()));
        }
        d.license().ifPresent(l -> lines.add(Component.translatable("schematicbrowser.screen.license", l)));
        if (y > bottom) {
            return;
        }
        graphics.text(font, font.plainSubstrByWidth(d.summary().name(), w), x, y, WHITE);
        y += 12;
        for (Component line : lines) {
            if (y > bottom) {
                return;
            }
            graphics.text(font, font.substrByWidth(line, w).getString(), x, y, GRAY);
            y += 10;
        }
        y += 4;
        for (FormattedCharSequence line : font.split(Component.literal(d.description()), w)) {
            if (y > bottom) {
                break;
            }
            graphics.text(font, line, x, y, WHITE);
            y += 10;
        }
    }

    private void renderStatus(GuiGraphicsExtractor graphics) {
        BrowserLayout.Rect area = layout.status();
        int y = area.y();
        int x = area.x();
        if (state.searching()) {
            graphics.text(font, Component.translatable("schematicbrowser.screen.loading"), x, y, GRAY);
        } else if (state.downloading()) {
            int percent = state.progressPercent();
            Component text = percent < 0
                    ? Component.translatable("schematicbrowser.screen.progress_bytes", state.downloadedBytes() / 1024)
                    : Component.translatable("schematicbrowser.screen.progress", percent);
            graphics.text(font, text, x, y, GRAY);
        } else if (state.message().isPresent()) {
            BrowserState.Message m = state.message().get();
            Component text = Component.translatable(m.key(), m.args().toArray());
            for (FormattedCharSequence line : font.split(text, area.width())) {
                if (y + BrowserLayout.LINE > area.bottom()) {
                    break;
                }
                graphics.text(font, line, x, y, m.error() ? RED : WHITE);
                y += BrowserLayout.LINE;
            }
        } else if (state.hasSource()) {
            Component text = Component.translatable("schematicbrowser.screen.page", state.page().page() + 1);
            graphics.text(font, text, x, y, GRAY);
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
