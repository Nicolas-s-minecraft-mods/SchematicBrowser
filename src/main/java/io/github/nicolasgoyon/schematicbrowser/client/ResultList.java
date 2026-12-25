package io.github.nicolasgoyon.schematicbrowser.client;

import io.github.nicolasgoyon.schematicbrowser.source.SchematicSummary;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The list of the search results. */
final class ResultList extends ObjectSelectionList<ResultList.Row> {
    private static final int ROW_HEIGHT = 24;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFA0A0A0;

    private final Consumer<SchematicSummary> onSelect;

    ResultList(Minecraft minecraft, int x, int y, int width, int height, Consumer<SchematicSummary> onSelect) {
        super(minecraft, width, height, y, ROW_HEIGHT);
        setX(x);
        this.onSelect = onSelect;
    }

    /** Shows the results. */
    void show(List<SchematicSummary> items) {
        replaceEntries(items.stream().map(Row::new).toList());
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

    /** One result. */
    final class Row extends ObjectSelectionList.Entry<Row> {
        private final SchematicSummary summary;

        Row(SchematicSummary summary) {
            this.summary = summary;
        }

        @Override
        public void extractContent(
                GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
            int x = getContentX();
            int y = getContentY();
            var font = minecraft.font;
            graphics.text(font, font.plainSubstrByWidth(summary.name(), getContentWidth()), x, y, WHITE);
            Component author = Component.translatable("schematicbrowser.screen.by", summary.author());
            graphics.text(font, author, x, y + 10, GRAY);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            setSelected(this);
            onSelect.accept(summary);
            return true;
        }

        @Override
        public Component getNarration() {
            return Component.translatable("narrator.select", summary.name());
        }
    }
}
