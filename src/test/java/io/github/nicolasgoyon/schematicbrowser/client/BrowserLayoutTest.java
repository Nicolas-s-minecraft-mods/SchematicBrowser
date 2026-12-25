package io.github.nicolasgoyon.schematicbrowser.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.nicolasgoyon.schematicbrowser.client.BrowserLayout.Rect;
import io.github.nicolasgoyon.schematicbrowser.client.BrowserLayout.Widget;
import io.github.nicolasgoyon.schematicbrowser.source.Sort;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The widgets and the text areas of the browser screen do not overlap and stay on the screen. */
class BrowserLayoutTest {
    /** The scaled sizes of the game: 320x240 is the smallest. 854x480 gives 427x240 and 854x480. */
    private static final int[][] SIZES = {
        {320, 240}, {427, 240}, {480, 270}, {640, 360}, {640, 480}, {683, 384}, {854, 480}, {960, 540},
        {1280, 720}, {1920, 1080}, {2560, 1440},
    };
    /** The smallest height of the details text: four lines. */
    private static final int MIN_DETAILS = 4 * BrowserLayout.LINE;

    private static JsonObject lang(String language) throws IOException {
        String path = "/assets/schematicbrowser/lang/" + language + ".json";
        try (InputStream in = BrowserLayoutTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    /** A text width with 6 units for each character: wider than most characters of the font of the game. */
    private static int measure(String text) {
        return text.length() * 6;
    }

    /** The widths of the widest texts of the widgets in a language, with the format "Name: value" of a cycle button. */
    private static ToIntFunction<Widget> texts(String language) throws IOException {
        JsonObject lang = lang(language);
        String done = language.equals("fr_fr") ? "Terminé" : "Done";
        int sort = 0;
        for (Sort value : Sort.values()) {
            sort = Math.max(sort, measure(lang.get("schematicbrowser.screen.sort").getAsString() + ": "
                    + lang.get(value.translationKey()).getAsString()));
        }
        int widestSort = sort;
        int filter = measure(lang.get("schematicbrowser.screen.filter").getAsString() + ": "
                + lang.get("schematicbrowser.screen.no_filter").getAsString());
        return widget -> switch (widget) {
            case SEARCH_BOX, LIST -> 0;
            case SEARCH -> measure(lang.get("schematicbrowser.screen.search").getAsString());
            case SORT -> widestSort;
            case FILTER -> filter;
            case PREVIOUS -> measure(lang.get("schematicbrowser.screen.previous").getAsString());
            case NEXT -> measure(lang.get("schematicbrowser.screen.next").getAsString());
            case DOWNLOAD -> measure(lang.get("schematicbrowser.screen.download").getAsString());
            case PLACE -> measure(lang.get("schematicbrowser.screen.place").getAsString());
            case KEEP_BOTH -> measure(lang.get("schematicbrowser.screen.keep_both").getAsString());
            case REPLACE -> measure(lang.get("schematicbrowser.screen.replace").getAsString());
            case WEBSITE -> measure(lang.get("schematicbrowser.screen.website").getAsString());
            case DONE -> measure(done);
        };
    }

    private static void check(int width, int height, ToIntFunction<Widget> texts, String name) {
        BrowserLayout layout = BrowserLayout.of(width, height, texts);
        String at = name + " " + width + "x" + height;
        Map<Widget, Rect> widgets = layout.widgets();
        assertEquals(Widget.values().length, widgets.size(), at);
        List<String> names = new ArrayList<>();
        List<Rect> rects = new ArrayList<>();
        assertEquals(widgets.get(Widget.DOWNLOAD), widgets.get(Widget.KEEP_BOTH), at);
        assertEquals(widgets.get(Widget.PLACE), widgets.get(Widget.REPLACE), at);
        for (Widget widget : Widget.values()) {
            if (widget == Widget.KEEP_BOTH || widget == Widget.REPLACE) {
                // The screen shows these buttons in place of "Download" and "Load".
                continue;
            }
            names.add(widget.name());
            rects.add(widgets.get(widget));
        }
        names.add("details text");
        rects.add(layout.details());
        names.add("status text");
        rects.add(layout.status());
        for (int i = 0; i < rects.size(); i++) {
            Rect a = rects.get(i);
            assertTrue(a.x() >= 0 && a.y() >= 0 && a.right() <= width && a.bottom() <= height,
                    at + ": " + names.get(i) + " is outside the screen: " + a);
            for (int j = i + 1; j < rects.size(); j++) {
                assertFalse(a.intersects(rects.get(j)),
                        at + ": " + names.get(i) + " " + a + " overlaps " + names.get(j) + " " + rects.get(j));
            }
        }
        assertTrue(layout.details().height() >= MIN_DETAILS, at + ": the details area is too small");
        assertTrue(widgets.get(Widget.LIST).height() >= 4 * BrowserLayout.ROW, at + ": the list is too small");
        Rect text = layout.textBelowPicture();
        assertTrue(text.height() >= MIN_DETAILS, at + ": the text below the picture is too small");
        layout.picture().ifPresent(picture -> {
            assertFalse(picture.intersects(text), at + ": the picture overlaps the text");
            assertTrue(picture.y() >= layout.details().y() && text.bottom() <= layout.details().bottom(),
                    at + ": the picture or the text is outside the details");
        });
        // The title is at the top center, from 8 to 17.
        for (Rect rect : rects) {
            assertTrue(rect.y() >= BrowserLayout.TOP, at + ": a rectangle covers the title: " + rect);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void noWidgetOverlapsAnotherWidget(String language) throws IOException {
        ToIntFunction<Widget> texts = texts(language);
        for (int[] size : SIZES) {
            check(size[0], size[1], texts, language);
        }
        for (int width = 320; width <= 1000; width++) {
            check(width, 240, texts, language);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void buttonsAreWideEnoughForTheirTextFrom427Wide(String language) throws IOException {
        ToIntFunction<Widget> texts = texts(language);
        for (int width = 427; width <= 1000; width++) {
            BrowserLayout layout = BrowserLayout.of(width, 240, texts);
            for (Widget widget : Widget.values()) {
                int text = texts.applyAsInt(widget);
                if (text > 0) {
                    assertTrue(layout.widget(widget).width() >= text + 4,
                            language + " " + width + ": the text of " + widget + " is cut");
                }
            }
        }
    }

    @Test
    void doneIsAtTheBottomRight() {
        BrowserLayout layout = BrowserLayout.of(427, 240, widget -> 0);
        Rect done = layout.widget(Widget.DONE);
        assertEquals(427 - BrowserLayout.MARGIN, done.right());
        assertEquals(240 - 6, done.bottom());
        assertTrue(layout.widget(Widget.PLACE).bottom() <= done.y(), "Load is above Done");
    }

    @Test
    void wideScreenKeepsTheActionButtonsOnOneRow() {
        BrowserLayout layout = BrowserLayout.of(854, 480, widget -> 0);
        int y = layout.widget(Widget.DONE).y();
        assertEquals(y, layout.widget(Widget.WEBSITE).y());
        assertEquals(y, layout.widget(Widget.DOWNLOAD).y());
        assertEquals(y, layout.widget(Widget.PLACE).y());
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void theDetailsShowAPictureFrom480x270(String language) throws IOException {
        for (int[] size : SIZES) {
            if (size[0] >= 480) {
                assertTrue(BrowserLayout.of(size[0], size[1], texts(language)).picture().isPresent(),
                        language + " " + size[0] + "x" + size[1] + ": no picture");
            }
        }
        Rect picture = BrowserLayout.of(960, 540, texts(language)).picture().orElseThrow();
        assertEquals(picture.width() * 9 / 16, picture.height());
    }

    @Test
    void aPictureKeepsItsProportionsAtTheCenter() {
        Rect area = new Rect(10, 20, 160, 90);
        assertEquals(new Rect(10, 20, 160, 90), area.fit(1920, 1080));
        assertEquals(new Rect(45, 20, 90, 90), area.fit(50, 50));
        assertEquals(new Rect(10, 57, 160, 16), area.fit(1000, 100));
        assertTrue(area.contains(10, 20));
        assertFalse(area.contains(170, 20));
    }
}
