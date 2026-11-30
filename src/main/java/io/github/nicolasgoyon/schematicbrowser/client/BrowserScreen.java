package io.github.nicolasgoyon.schematicbrowser.client;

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
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

/**
 * The browser screen: a search field, the filters, the list of results, the details of the selected schematic, and
 * the buttons to download the file and to load it in Forgematica.
 *
 * <p>The requests run on the worker threads. Their results come back to the client thread with
 * {@code Minecraft.execute}.
 */
public final class BrowserScreen extends Screen {
    private static final int MARGIN = 10;
    private static final int ROW = 20;
    private static final int WHITE = 0xFFFFFF;
    private static final int GRAY = 0xA0A0A0;
    private static final int RED = 0xFF5555;

    @Nullable
    private final Screen parent;
    private final BrowserServices services;
    private final Optional<SourceClient> client;
    private final BrowserState state;
    private String category = "";
    private Sort sort = Sort.POPULAR;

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
        this.state = new BrowserState(client.isPresent());
    }

    @Override
    protected void init() {
        int half = width / 2;
        int top = 24;
        String text = searchBox == null ? "" : searchBox.getValue();
        searchBox = new EditBox(font, MARGIN, top, half - MARGIN - 64, ROW,
                Component.translatable("schematicbrowser.screen.search"));
        searchBox.setHint(Component.translatable("schematicbrowser.screen.search_hint"));
        searchBox.setValue(text);
        addRenderableWidget(searchBox);
        addRenderableWidget(Button.builder(Component.translatable("schematicbrowser.screen.search"), b -> search(0))
                .bounds(half - 60, top, 54, ROW).build());

        addRenderableWidget(CycleButton.<Sort>builder(s -> Component.translatable(s.translationKey()))
                .withValues(Sort.values())
                .withInitialValue(sort)
                .create(half + 4, top, 120, ROW, Component.translatable("schematicbrowser.screen.sort"),
                        (button, value) -> {
                            sort = value;
                            search(0);
                        }));
        List<String> categories = new ArrayList<>();
        categories.add("");
        client.ifPresent(c -> categories.addAll(c.source().categories()));
        addRenderableWidget(CycleButton.<String>builder(BrowserScreen::categoryName)
                .withValues(categories)
                .withInitialValue(categories.contains(category) ? category : "")
                .create(half + 128, top, Math.max(60, width - half - 128 - MARGIN), ROW,
                        Component.translatable("schematicbrowser.screen.category"),
                        (button, value) -> {
                            category = value;
                            search(0);
                        }));

        int listTop = top + ROW + 6;
        int bottom = height - 2 * ROW - 14;
        list = new ResultList(minecraft, MARGIN, listTop, half - MARGIN - 4, bottom - listTop, this::select);
        list.show(state.page().items());
        addRenderableWidget(list);

        int buttons = height - ROW - 6;
        previous = addRenderableWidget(Button.builder(Component.translatable("schematicbrowser.screen.previous"),
                b -> search(state.query().page() - 1)).bounds(MARGIN, buttons, 60, ROW).build());
        next = addRenderableWidget(Button.builder(Component.translatable("schematicbrowser.screen.next"),
                b -> search(state.query().page() + 1)).bounds(MARGIN + 64, buttons, 60, ROW).build());
        download = addRenderableWidget(Button.builder(Component.translatable("schematicbrowser.screen.download"),
                b -> download(ExistingFile.STOP)).bounds(half + 4, buttons, 80, ROW).build());
        place = addRenderableWidget(Button.builder(Component.translatable("schematicbrowser.screen.place"),
                b -> place()).bounds(half + 88, buttons, 110, ROW).build());
        keepBoth = addRenderableWidget(Button.builder(Component.translatable("schematicbrowser.screen.keep_both"),
                b -> download(ExistingFile.KEEP_BOTH)).bounds(half + 4, buttons - ROW - 4, 80, ROW).build());
        replace = addRenderableWidget(Button.builder(Component.translatable("schematicbrowser.screen.replace"),
                b -> download(ExistingFile.REPLACE)).bounds(half + 88, buttons - ROW - 4, 80, ROW).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(width - MARGIN - 60, buttons, 60, ROW).build());
        setInitialFocus(searchBox);
        updateButtons();
        if (state.hasSource() && state.page().items().isEmpty() && !state.searching()) {
            search(0);
        }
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
        var unused = future.whenComplete((result, error) -> minecraft.execute(() -> {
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
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchBox.isFocused() && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            search(0);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 8, WHITE);
        renderDetails(graphics);
        renderStatus(graphics);
    }

    private void renderDetails(GuiGraphics graphics) {
        int x = width / 2 + 4;
        int y = 24 + ROW + 8;
        int w = width - x - MARGIN;
        if (state.loadingDetails()) {
            graphics.drawString(font, Component.translatable("schematicbrowser.screen.loading"), x, y, GRAY);
            return;
        }
        if (state.details().isEmpty()) {
            if (state.hasSource() && !state.page().items().isEmpty()) {
                graphics.drawString(font, Component.translatable("schematicbrowser.screen.select"), x, y, GRAY);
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
        graphics.drawString(font, font.plainSubstrByWidth(d.summary().name(), w), x, y, WHITE);
        y += 12;
        for (Component line : lines) {
            graphics.drawString(font, line, x, y, GRAY);
            y += 10;
        }
        y += 4;
        int bottom = height - 3 * ROW - 24;
        for (FormattedCharSequence line : font.split(Component.literal(d.description()), w)) {
            if (y > bottom) {
                break;
            }
            graphics.drawString(font, line, x, y, WHITE);
            y += 10;
        }
    }

    private void renderStatus(GuiGraphics graphics) {
        int y = height - 2 * ROW - 8;
        int x = MARGIN;
        if (state.searching()) {
            graphics.drawString(font, Component.translatable("schematicbrowser.screen.loading"), x, y, GRAY);
        } else if (state.downloading()) {
            int percent = state.progressPercent();
            Component text = percent < 0
                    ? Component.translatable("schematicbrowser.screen.progress_bytes", state.downloadedBytes() / 1024)
                    : Component.translatable("schematicbrowser.screen.progress", percent);
            graphics.drawString(font, text, x, y, GRAY);
        } else if (state.message().isPresent()) {
            BrowserState.Message m = state.message().get();
            Component text = Component.translatable(m.key(), m.args().toArray());
            for (FormattedCharSequence line : font.split(text, width / 2 - MARGIN - 4)) {
                graphics.drawString(font, line, x, y, m.error() ? RED : WHITE);
                y += 10;
            }
        } else if (state.hasSource()) {
            Component text = Component.translatable("schematicbrowser.screen.page", state.page().page() + 1);
            graphics.drawString(font, text, x, y, GRAY);
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
