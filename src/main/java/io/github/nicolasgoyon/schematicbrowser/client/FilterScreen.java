package io.github.nicolasgoyon.schematicbrowser.client;

import io.github.nicolasgoyon.schematicbrowser.source.Site;
import io.github.nicolasgoyon.schematicbrowser.source.SourceClient;
import io.github.nicolasgoyon.schematicbrowser.source.SourceException;
import io.github.nicolasgoyon.schematicbrowser.source.Tag;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * The screen to select a site and a tag. The list shows the tags of the selected site.
 *
 * <p>A click on a tag shows the results. The button "Done" shows the results of the site.
 */
final class FilterScreen extends Screen {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFA0A0A0;
    private static final int RED = 0xFFFF5555;
    private static final int MAX_WIDTH = 320;
    private static final int ROW_HEIGHT = 16;

    private final BrowserScreen parent;
    private final SourceClient client;
    private Optional<Site> site;
    private Optional<Tag> tag;
    private List<Tag> tags = List.of();
    private Optional<Component> message = Optional.empty();
    private boolean failed;
    private int ticket;

    private EditBox searchBox;
    private TagList list;

    FilterScreen(BrowserScreen parent, SourceClient client, Optional<Site> site, Optional<Tag> tag) {
        super(Component.translatable("schematicbrowser.screen.filter_title"));
        this.parent = parent;
        this.client = client;
        this.site = site;
        this.tag = tag;
    }

    @Override
    protected void init() {
        int w = Math.min(MAX_WIDTH, width - 2 * BrowserLayout.MARGIN);
        int x = (width - w) / 2;
        int half = (w - BrowserLayout.GAP) / 2;
        int top = BrowserLayout.TOP;
        List<Optional<Site>> sites = new ArrayList<>();
        sites.add(Optional.empty());
        client.source().sites().forEach(s -> sites.add(Optional.of(s)));
        CycleButton<Optional<Site>> siteButton = addRenderableWidget(CycleButton.<Optional<Site>>builder(
                s -> s.<Component>map(value -> Component.literal(value.name()))
                        .orElseGet(() -> Component.translatable("schematicbrowser.screen.all_sites")), site)
                .withValues(sites)
                .create(x, top, half, BrowserLayout.ROW, Component.translatable("schematicbrowser.screen.site"),
                        (button, value) -> {
                            site = value;
                            // The new site can have no schematic with the tag.
                            tag = Optional.empty();
                            load();
                        }));
        siteButton.active = sites.size() > 1;

        String text = searchBox == null ? "" : searchBox.getValue();
        searchBox = new EditBox(font, x + half + BrowserLayout.GAP, top, w - half - BrowserLayout.GAP,
                BrowserLayout.ROW, Component.translatable("schematicbrowser.screen.tag_hint"));
        searchBox.setHint(Component.translatable("schematicbrowser.screen.tag_hint"));
        searchBox.setValue(text);
        searchBox.setResponder(value -> showTags());
        addRenderableWidget(searchBox);

        int listY = top + BrowserLayout.ROW + 6;
        int doneY = height - BrowserLayout.ROW - 6;
        list = addRenderableWidget(new TagList(minecraft, x, listY, w, doneY - 6 - listY));
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> choose(tag))
                .bounds(x + w - half, doneY, half, BrowserLayout.ROW).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(x, doneY, half, BrowserLayout.ROW).build());
        setInitialFocus(searchBox);
        if (tags.isEmpty()) {
            load();
        } else {
            showTags();
        }
    }

    private void load() {
        int current = ++ticket;
        tags = List.of();
        failed = false;
        message = Optional.of(Component.translatable("schematicbrowser.screen.loading"));
        list.show(List.of());
        var _ = client.tags(site.map(Site::id)).whenComplete((result, error) -> minecraft.execute(() -> {
            if (current != ticket) {
                return;
            }
            if (error == null) {
                tags = result;
                showTags();
            } else {
                Throwable cause = error instanceof CompletionException && error.getCause() != null
                        ? error.getCause() : error;
                failed = true;
                message = Optional.of(Component.translatable((cause instanceof SourceException e
                        ? e.reason() : SourceException.Cause.NETWORK).translationKey()));
            }
        }));
    }

    /** Shows the tags with the text of the search field. */
    private void showTags() {
        if (tags.isEmpty()) {
            return;
        }
        List<Tag> found = Tag.find(tags, searchBox.getValue(), language());
        List<Optional<Tag>> rows = new ArrayList<>();
        if (searchBox.getValue().isBlank()) {
            rows.add(Optional.empty());
        }
        found.forEach(t -> rows.add(Optional.of(t)));
        list.show(rows);
        message = rows.isEmpty()
                ? Optional.of(Component.translatable("schematicbrowser.screen.no_tags"))
                : Optional.empty();
    }

    private String language() {
        return minecraft.getLanguageManager().getSelected();
    }

    private void choose(Optional<Tag> chosen) {
        minecraft.setScreen(parent);
        parent.filter(site, chosen);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 8, WHITE);
        message.ifPresent(text -> graphics.centeredText(
                font, text, width / 2, list.getY() + 10, failed ? RED : GRAY));
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    /** The list of the tags. The first row is for all the tags. */
    private final class TagList extends ObjectSelectionList<TagList.Row> {
        TagList(Minecraft minecraft, int x, int y, int width, int height) {
            super(minecraft, width, height, y, ROW_HEIGHT);
            setX(x);
        }

        void show(List<Optional<Tag>> values) {
            List<Row> rows = values.stream().map(Row::new).toList();
            replaceEntries(rows);
            rows.stream().filter(row -> row.value.equals(tag)).findFirst().ifPresent(this::setSelected);
            setScrollAmount(0);
        }

        @Override
        public int getRowWidth() {
            return width - 12;
        }

        @Override
        protected int scrollBarX() {
            return getX() + width - 6;
        }

        /** One tag, or all the tags for an empty value. */
        private final class Row extends ObjectSelectionList.Entry<Row> {
            private final Optional<Tag> value;

            Row(Optional<Tag> value) {
                this.value = value;
            }

            private Component text() {
                return value.<Component>map(t -> Component.literal(t.name(language())))
                        .orElseGet(() -> Component.translatable("schematicbrowser.screen.all_tags"));
            }

            @Override
            public void extractContent(
                    GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
                graphics.text(font, font.substrByWidth(text(), getContentWidth()).getString(), getContentX(),
                        getContentY() + 2, hovered ? WHITE : GRAY);
            }

            @Override
            public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
                choose(value);
                return true;
            }

            @Override
            public boolean keyPressed(KeyEvent event) {
                if (event.isSelection()) {
                    choose(value);
                    return true;
                }
                return super.keyPressed(event);
            }

            @Override
            public Component getNarration() {
                return Component.translatable("narrator.select", text());
            }
        }
    }
}
