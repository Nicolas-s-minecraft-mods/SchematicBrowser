package io.github.nicolasgoyon.schematicbrowser;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.nicolasgoyon.schematicbrowser.client.BrowserState;
import io.github.nicolasgoyon.schematicbrowser.download.DownloadError;
import io.github.nicolasgoyon.schematicbrowser.litematica.PlacementResult;
import io.github.nicolasgoyon.schematicbrowser.source.Sort;
import io.github.nicolasgoyon.schematicbrowser.source.SourceException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Each text key that the code uses has a text in each language. */
class LangKeysTest {
    private static JsonObject lang(String language) throws IOException {
        String path = "/assets/schematicbrowser/lang/" + language + ".json";
        try (InputStream in = LangKeysTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void eachDownloadErrorHasAText(String language) throws IOException {
        JsonObject texts = lang(language);
        for (DownloadError error : DownloadError.values()) {
            assertTrue(texts.has(error.translationKey()), language + ": " + error.translationKey());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void eachSourceErrorAndSortHasAText(String language) throws IOException {
        JsonObject texts = lang(language);
        for (SourceException.Cause cause : SourceException.Cause.values()) {
            assertTrue(texts.has(cause.translationKey()), language + ": " + cause.translationKey());
        }
        for (Sort sort : Sort.values()) {
            assertTrue(texts.has(sort.translationKey()), language + ": " + sort.translationKey());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void eachPlacementResultHasATextWithTheFileName(String language) throws IOException {
        JsonObject texts = lang(language);
        for (PlacementResult result : PlacementResult.values()) {
            assertTrue(texts.has(result.translationKey()), language + ": " + result.translationKey());
            assertTrue(texts.get(result.translationKey()).getAsString().contains("%s"), result.translationKey());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void eachMessageOfTheScreenHasAText(String language) throws IOException {
        JsonObject texts = lang(language);
        for (String key : new String[] {BrowserState.NO_SOURCE, BrowserState.NO_RESULTS, BrowserState.DOWNLOADED,
                BrowserState.FILE_EXISTS_QUESTION}) {
            assertTrue(texts.has(key), language + ": " + key);
        }
    }
}
