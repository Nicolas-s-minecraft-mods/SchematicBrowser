package io.github.nicolasgoyon.schematicbrowser.gametest;

import io.github.nicolasgoyon.schematicbrowser.SchematicBrowser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests for the start of the mod on a dedicated server.
 *
 * <p>The GameTest server is a dedicated server. These tests show that the client-only mod does not stop the start of a
 * dedicated server.
 */
@GameTestHolder(SchematicBrowser.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StartupGameTests {
    private StartupGameTests() {
    }

    /** The dedicated server starts with the mod file. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void serverStartsWithTheMod(GameTestHelper helper) {
        helper.assertTrue(ModList.get().isLoaded(SchematicBrowser.MOD_ID), "The mod file must be loaded");
        helper.succeed();
    }
}
