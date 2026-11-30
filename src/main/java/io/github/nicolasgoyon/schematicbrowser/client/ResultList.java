package io.github.nicolasgoyon.schematicbrowser.client;

import io.github.nicolasgoyon.schematicbrowser.source.SchematicSummary;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.network.chat.Component;

/** The list of the search results. */
final class ResultList extends ObjectSelectionList<ResultList.Row> {
    private static final int ROW_HEIGHT = 24;
    private static final int WHITE = 0xFFFFFF;
    private static final int GRAY = 0xA0A0A0;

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
    protected int getScrollbarPosition() {
        return getX() + width - 6;
    }

    /** One result. */
    final class Row extends ObjectSelectionList.Entry<Row> {
        private final SchematicSummary summary;

        Row(SchematicSummary summary) {
            this.summary = summary;
        }

        @Override
        public void render(
                GuiGraphics graphics, int index, int top, int left, int rowWidth, int rowHeight, int mouseX,
                int mouseY, boolean hovering, float partialTick) {
            var font = minecraft.font;
            graphics.drawString(font, font.plainSubstrByWidth(summary.name(), rowWidth - 4), left + 2, top + 2, WHITE);
            Component author = Component.translatable("schematicbrowser.screen.by", summary.author());
            graphics.drawString(font, author, left + 2, top + 12, GRAY);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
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
