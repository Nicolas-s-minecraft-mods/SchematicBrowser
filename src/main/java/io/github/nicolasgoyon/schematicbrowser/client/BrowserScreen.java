package io.github.nicolasgoyon.schematicbrowser.client;

import io.github.nicolasgoyon.schematicbrowser.client.BrowserLayout.Widget;
import io.github.nicolasgoyon.schematicbrowser.download.DownloadError;
import io.github.nicolasgoyon.schematicbrowser.download.DownloadException;
import io.github.nicolasgoyon.schematicbrowser.download.DownloadRequest;
import io.github.nicolasgoyon.schematicbrowser.download.ExistingFile;
import io.github.nicolasgoyon.schematicbrowser.source.SchematicDetails;
import io.github.nicolasgoyon.schematicbrowser.source.SchematicSummary;
import io.github.nicolasgoyon.schematicbrowser.source.SearchQuery;
import io.github.nicolasgoyon.schematicbrowser.source.Site;
import io.github.nicolasgoyon.schematicbrowser.source.Sort;
import io.github.nicolasgoyon.schematicbrowser.source.SourceClient;
import io.github.nicolasgoyon.schematicbrowser.source.SourceException;
import io.github.nicolasgoyon.schematicbrowser.source.Tag;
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
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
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
    private static final int BLUE = 0xFF8CC8FF;
    private static final int MAX_TAG_LINES = 3;

    @Nullable
    private final Screen parent;
    private final BrowserServices services;
    private final Optional<SourceClient> client;
    private final Optional<PictureTextures> pictures;
    private final BrowserState state;
    private Optional<Site> site = Optional.empty();
    private Optional<Tag> tag = Optional.empty();
    private Sort sort = Sort.POPULAR;

    /** The tags on the screen. The render method fills the list, and a click reads it. */
    private final List<TagText> tagTexts = new ArrayList<>();

    private record TagText(Tag tag, BrowserLayout.Rect area) {
    }

    private BrowserLayout layout;
    private EditBox searchBox;
    private ResultList list;
    private Button previous;
    private Button next;
    private Button download;
    private Button place;
    private Button website;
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
        BrowserLayout layout = BrowserLayout.of(width, height, this::textWidth);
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
        Button filter = addRenderableWidget(bounds(Button.builder(filterText(),
                b -> client.ifPresent(c -> minecraft.setScreen(new FilterScreen(this, c, site, tag)))),
                layout.widget(Widget.FILTER)));
        filter.active = client.isPresent();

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
        website = addRenderableWidget(bounds(Button.builder(
                Component.translatable("schematicbrowser.screen.website"),
                b -> page().ifPresent(uri -> ConfirmLinkScreen.confirmLinkNow(this, uri, true))),
                layout.widget(Widget.WEBSITE)));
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
    private int textWidth(Widget widget) {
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
            case FILTER -> font.width(CommonComponents.optionNameValue(
                    Component.translatable("schematicbrowser.screen.filter"),
                    Component.translatable("schematicbrowser.screen.no_filter")));
            case PREVIOUS -> font.width(Component.translatable("schematicbrowser.screen.previous"));
            case NEXT -> font.width(Component.translatable("schematicbrowser.screen.next"));
            case DOWNLOAD -> font.width(Component.translatable("schematicbrowser.screen.download"));
            case PLACE -> font.width(Component.translatable("schematicbrowser.screen.place"));
            case KEEP_BOTH -> font.width(Component.translatable("schematicbrowser.screen.keep_both"));
            case REPLACE -> font.width(Component.translatable("schematicbrowser.screen.replace"));
            case WEBSITE -> font.width(Component.translatable("schematicbrowser.screen.website"));
            case DONE -> font.width(CommonComponents.GUI_DONE);
        };
    }

    /** The text of the filter button: the site and the tag. The button scrolls a text that is too long. */
    private Component filterText() {
        List<String> parts = new ArrayList<>();
        site.ifPresent(s -> parts.add(s.name()));
        tag.ifPresent(t -> parts.add(t.name(minecraft.getLanguageManager().getSelected())));
        return CommonComponents.optionNameValue(Component.translatable("schematicbrowser.screen.filter"),
                parts.isEmpty()
                        ? Component.translatable("schematicbrowser.screen.no_filter")
                        : Component.literal(String.join(", ", parts)));
    }

    /** Shows the results of a site and a tag. The filter screen and the tags of the details call this method. */
    void filter(Optional<Site> newSite, Optional<Tag> newTag) {
        site = newSite;
        tag = newTag;
        rebuildWidgets();
        search(0);
    }

    /** The author of a schematic, with the site when the source gives it. */
    static Component author(SchematicSummary summary) {
        return summary.site().isPresent()
                ? Component.translatable("schematicbrowser.screen.by_on", summary.author(), summary.site().get().name())
                : Component.translatable("schematicbrowser.screen.by", summary.author());
    }

    /** The web page of the selected schematic. */
    private Optional<URI> page() {
        return state.selected().flatMap(SchematicSummary::page);
    }

    private void updateButtons() {
        previous.active = state.hasPrevious();
        next.active = state.hasNext();
        download.active = state.canDownload();
        website.active = page().isPresent();
        place.active = state.canPlace() && minecraft != null && minecraft.player != null;
        download.visible = !state.conflict();
        place.visible = !state.conflict();
        keepBoth.visible = state.conflict();
        replace.visible = state.conflict();
    }

    private void search(int page) {
        if (client.isEmpty() || page < 0) {
            return;
        }
        SearchQuery query = new SearchQuery(searchBox.getValue(),
                site.map(Site::id), tag.map(Tag::id), Optional.empty(), sort, page,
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
        for (TagText text : tagTexts) {
            if (text.area().contains(event.x(), event.y())) {
                filter(site, Optional.of(text.tag()));
                return true;
            }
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
        renderDetails(graphics, mouseX, mouseY);
        renderStatus(graphics);
    }

    /** Draws the tags on one line or more. Gives the top side of the next text. */
    private int renderTags(GuiGraphicsExtractor graphics, List<Tag> tags, BrowserLayout.Rect area, int top,
            int maxLines, int mouseX, int mouseY) {
        String language = minecraft.getLanguageManager().getSelected();
        int x = area.x();
        int y = top;
        int line = 1;
        for (Tag t : tags) {
            String name = font.plainSubstrByWidth("#" + t.name(language), area.width());
            int w = font.width(name);
            if (x > area.x() && x + w > area.right()) {
                if (line == maxLines) {
                    break;
                }
                line++;
                x = area.x();
                y += BrowserLayout.LINE;
            }
            BrowserLayout.Rect rect = new BrowserLayout.Rect(x, y, w, BrowserLayout.LINE);
            tagTexts.add(new TagText(t, rect));
            graphics.text(font, name, x, y, rect.contains(mouseX, mouseY) ? WHITE : BLUE);
            x += w + 6;
        }
        return tags.isEmpty() ? top : y + BrowserLayout.LINE;
    }

    private void renderDetails(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        tagTexts.clear();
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
        if (y > bottom) {
            return;
        }
        graphics.text(font, font.plainSubstrByWidth(d.summary().name(), w), x, y, WHITE);
        y += 12;
        if (y > bottom) {
            return;
        }
        graphics.text(font, font.substrByWidth(author(d.summary()), w).getString(), x, y, GRAY);
        y += BrowserLayout.LINE;
        if (y > bottom) {
            return;
        }
        int freeLines = (bottom - y) / BrowserLayout.LINE;
        y = renderTags(graphics, d.summary().tags(), area, y, Math.clamp(freeLines, 1, MAX_TAG_LINES), mouseX, mouseY);
        List<Component> lines = new ArrayList<>();
        List<String> facts = new ArrayList<>();
        d.summary().gameVersion().ifPresent(
                v -> facts.add(Component.translatable("schematicbrowser.screen.version", v).getString()));
        if (d.summary().downloads() >= 0) {
            facts.add(Component.translatable("schematicbrowser.screen.downloads", d.summary().downloads()).getString());
        }
        if (!facts.isEmpty()) {
            lines.add(Component.literal(String.join(", ", facts)));
        }
        d.size().ifPresent(s -> lines.add(Component.translatable("schematicbrowser.screen.size", s.x(), s.y(), s.z())));
        d.license().ifPresent(l -> lines.add(Component.translatable("schematicbrowser.screen.license", l)));
        for (Component line : lines) {
            if (y > bottom) {
                return;
            }
            graphics.text(font, font.substrByWidth(line, w).getString(), x, y, GRAY);
            y += BrowserLayout.LINE;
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
