package io.github.nicolasgoyon.schematicbrowser.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.ToIntFunction;

/**
 * The positions of the widgets and of the text areas of the browser screen, for a screen size. The class uses no class
 * of the game, so the unit tests can check the layout.
 *
 * <p>The left column has the search field, the list of results, the status text and the page buttons. The right
 * column has the filters, the details text and the action buttons. The buttons get the width of their text, with a
 * minimum width. When the buttons of a row do not fit in the column, they go on more rows. The details text uses the
 * space between the filters and the action buttons. The picture of the schematic is above this text when the space is
 * sufficient.
 */
public final class BrowserLayout {
    /** The space between the widgets and the sides of the screen. */
    public static final int MARGIN = 10;
    /** The height of a row of widgets. */
    public static final int ROW = 20;
    /** The space between two widgets. */
    public static final int GAP = 4;
    /** The top side of the first row of widgets, below the title. */
    public static final int TOP = 24;
    /** The space between the text of a button and its sides. */
    public static final int PADDING = 8;
    /** The height of a line of text. */
    public static final int LINE = 10;
    /** The number of lines of the status text. */
    public static final int STATUS_LINES = 3;

    /** The minimum height of the picture in the details. A smaller space shows no picture. */
    public static final int MIN_PICTURE = 40;
    /** The minimum height of the details text below the picture: the name and three lines. */
    public static final int MIN_TEXT = 4 * LINE + 2;

    /** The widgets of the browser screen. */
    public enum Widget {
        SEARCH_BOX(0),
        SEARCH(54),
        SORT(120),
        FILTER(100),
        LIST(0),
        PREVIOUS(60),
        NEXT(60),
        DOWNLOAD(80),
        PLACE(110),
        KEEP_BOTH(80),
        REPLACE(80),
        WEBSITE(60),
        DONE(60);

        private final int minWidth;

        Widget(int minWidth) {
            this.minWidth = minWidth;
        }
    }

    /**
     * A rectangle of the screen.
     *
     * @param x      the left side
     * @param y      the top side
     * @param width  the width
     * @param height the height
     */
    public record Rect(int x, int y, int width, int height) {
        /** The right side. */
        public int right() {
            return x + width;
        }

        /** The bottom side. */
        public int bottom() {
            return y + height;
        }

        /** True if the point is in the rectangle. */
        public boolean contains(double pointX, double pointY) {
            return pointX >= x && pointX < right() && pointY >= y && pointY < bottom();
        }

        /** The largest rectangle with the proportions of a picture, at the center of this rectangle. */
        public Rect fit(int pictureWidth, int pictureHeight) {
            double scale = Math.min((double) width / pictureWidth, (double) height / pictureHeight);
            int w = Math.clamp(Math.round(pictureWidth * scale), 1, width);
            int h = Math.clamp(Math.round(pictureHeight * scale), 1, height);
            return new Rect(x + (width - w) / 2, y + (height - h) / 2, w, h);
        }

        /** True if the two rectangles have a common area. */
        public boolean intersects(Rect other) {
            return x < other.right() && other.x < right() && y < other.bottom() && other.y < bottom();
        }
    }

    private final Map<Widget, Rect> widgets = new EnumMap<>(Widget.class);
    private final Rect details;
    private final Rect status;

    private BrowserLayout(Rect details, Rect status) {
        this.details = details;
        this.status = status;
    }

    /**
     * Calculates the layout for a screen size.
     *
     * @param width     the width of the screen
     * @param height    the height of the screen
     * @param textWidth the width of the widest text of a widget, or 0 for a widget with no text
     */
    public static BrowserLayout of(int width, int height, ToIntFunction<Widget> textWidth) {
        int half = width / 2;
        int leftX = MARGIN;
        int leftWidth = half - GAP - leftX;
        int rightX = half + GAP;
        int rightWidth = width - MARGIN - rightX;
        int buttonsY = height - ROW - 6;
        Map<Widget, Rect> placed = new EnumMap<>(Widget.class);

        // The left column: the search row, the list, the status text and the page buttons.
        int search = buttonWidth(Widget.SEARCH, textWidth, leftWidth / 2);
        placed.put(Widget.SEARCH_BOX, new Rect(leftX, TOP, leftWidth - search - GAP, ROW));
        placed.put(Widget.SEARCH, new Rect(leftX + leftWidth - search, TOP, search, ROW));
        int previous = buttonWidth(Widget.PREVIOUS, textWidth, (leftWidth - GAP) / 2);
        int next = buttonWidth(Widget.NEXT, textWidth, (leftWidth - GAP) / 2);
        placed.put(Widget.PREVIOUS, new Rect(leftX, buttonsY, previous, ROW));
        placed.put(Widget.NEXT, new Rect(leftX + previous + GAP, buttonsY, next, ROW));
        int statusY = buttonsY - STATUS_LINES * LINE - 2;
        Rect status = new Rect(leftX, statusY, leftWidth, STATUS_LINES * LINE);
        int listY = TOP + ROW + 6;
        placed.put(Widget.LIST, new Rect(leftX, listY, leftWidth, statusY - 4 - listY));

        // The right column, top: the sort and the filter on one row, or on two rows.
        int sort = buttonWidth(Widget.SORT, textWidth, rightWidth);
        int filter = buttonWidth(Widget.FILTER, textWidth, rightWidth);
        int filtersBottom;
        if (sort + GAP + filter <= rightWidth) {
            placed.put(Widget.SORT, new Rect(rightX, TOP, sort, ROW));
            placed.put(Widget.FILTER, new Rect(rightX + sort + GAP, TOP, rightWidth - sort - GAP, ROW));
            filtersBottom = TOP + ROW;
        } else {
            placed.put(Widget.SORT, new Rect(rightX, TOP, rightWidth, ROW));
            placed.put(Widget.FILTER, new Rect(rightX, TOP + ROW + GAP, rightWidth, ROW));
            filtersBottom = TOP + 2 * ROW + GAP;
        }

        // The right column, bottom: the rows of action buttons, from the bottom row upward.
        ToIntFunction<Widget> actionWidth = widget -> switch (widget) {
            case DOWNLOAD -> Math.max(textWidth.applyAsInt(widget), textWidth.applyAsInt(Widget.KEEP_BOTH));
            case PLACE -> Math.max(textWidth.applyAsInt(widget), textWidth.applyAsInt(Widget.REPLACE));
            default -> textWidth.applyAsInt(widget);
        };
        List<List<Widget>> rows = rows(rightWidth, actionWidth);
        int y = buttonsY;
        for (List<Widget> row : rows) {
            int x = rightX;
            for (Widget widget : row) {
                int w = buttonWidth(widget, actionWidth, rightWidth);
                if (widget == Widget.DONE) {
                    placed.put(widget, new Rect(rightX + rightWidth - w, y, w, ROW));
                } else {
                    placed.put(widget, new Rect(x, y, w, ROW));
                    x += w + GAP;
                }
            }
            y -= ROW + GAP;
        }
        // The question "Keep both" or "Replace" uses the places of "Download" and "Load".
        placed.put(Widget.KEEP_BOTH, placed.get(Widget.DOWNLOAD));
        placed.put(Widget.REPLACE, placed.get(Widget.PLACE));
        int detailsY = filtersBottom + 8;
        int detailsBottom = y + ROW;
        Rect details = new Rect(rightX, detailsY, rightWidth, Math.max(0, detailsBottom - detailsY));
        BrowserLayout layout = new BrowserLayout(details, status);
        layout.widgets.putAll(placed);
        return layout;
    }

    /**
     * The rows of the action buttons, from the bottom row upward. The groups are "Done", then "Website", then
     * "Download" and "Load". A group goes on the current row if it fits there, and else on a new row. A group that is
     * wider than the column puts each button on the current row if it fits there, and else on a new row.
     */
    private static List<List<Widget>> rows(int columnWidth, ToIntFunction<Widget> textWidth) {
        List<List<Widget>> groups = List.of(List.of(Widget.DONE), List.of(Widget.WEBSITE),
                List.of(Widget.DOWNLOAD, Widget.PLACE));
        List<List<Widget>> rows = new ArrayList<>();
        List<Widget> row = new ArrayList<>();
        int used = 0;
        for (List<Widget> group : groups) {
            int groupWidth = -GAP;
            for (Widget widget : group) {
                groupWidth += buttonWidth(widget, textWidth, columnWidth) + GAP;
            }
            List<List<Widget>> pieces = groupWidth <= columnWidth
                    ? List.of(group)
                    : group.stream().map(List::of).toList();
            for (List<Widget> piece : pieces) {
                int pieceWidth = -GAP;
                for (Widget widget : piece) {
                    pieceWidth += buttonWidth(widget, textWidth, columnWidth) + GAP;
                }
                if (!row.isEmpty() && used + GAP + pieceWidth > columnWidth) {
                    rows.add(row);
                    row = new ArrayList<>();
                    used = 0;
                }
                row.addAll(piece);
                used += (used == 0 ? 0 : GAP) + pieceWidth;
            }
        }
        rows.add(row);
        return rows;
    }

    private static int buttonWidth(Widget widget, ToIntFunction<Widget> textWidth, int maxWidth) {
        int text = textWidth.applyAsInt(widget);
        int wanted = Math.max(widget.minWidth, text == 0 ? 0 : text + PADDING);
        return Math.max(1, Math.min(wanted, maxWidth));
    }

    /** The rectangle of a widget. */
    public Rect widget(Widget widget) {
        return widgets.get(widget);
    }

    /** The rectangles of all the widgets. */
    public Map<Widget, Rect> widgets() {
        return Map.copyOf(widgets);
    }

    /** The area of the details, at the right, between the filters and the action buttons. */
    public Rect details() {
        return details;
    }

    /**
     * The area of the picture, at the top of the details area. The proportions are 16:9 when the text below has its
     * minimum height, and else the picture is lower. Empty when the details area is too small.
     */
    public Optional<Rect> picture() {
        int height = Math.min(details.width() * 9 / 16, details.height() - GAP - MIN_TEXT);
        return height < MIN_PICTURE
                ? Optional.empty()
                : Optional.of(new Rect(details.x(), details.y(), details.width(), height));
    }

    /** The area of the details text below the picture. With no picture, the text uses all the details area. */
    public Rect textBelowPicture() {
        return picture().map(p -> new Rect(details.x(), p.bottom() + GAP, details.width(),
                details.bottom() - p.bottom() - GAP)).orElse(details);
    }

    /** The area of the status text, at the left, between the list and the page buttons. */
    public Rect status() {
        return status;
    }
}
