package io.github.nicolasgoyon.schematicbrowser.gametest;

import io.github.nicolasgoyon.schematicbrowser.SchematicBrowser;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * In-game tests for the start of the mod on a dedicated server.
 *
 * <p>The GameTest server is a dedicated server. These tests show that the client-only mod does not stop the start of a
 * dedicated server.
 */
@EventBusSubscriber(modid = SchematicBrowser.MOD_ID)
public final class StartupGameTests {
    private static final Identifier STARTS = id("server_starts_with_the_mod");
    private static final int MAX_TICKS = 20;

    private StartupGameTests() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(SchematicBrowser.MOD_ID, path);
    }

    /** Registers the functions of the tests. */
    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION,
                registry -> registry.register(STARTS, StartupGameTests::serverStartsWithTheMod));
    }

    /** Registers the tests with their structure and their time limit. */
    @SubscribeEvent
    public static void onRegisterGameTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment =
                event.registerEnvironment(id("default"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(STARTS, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, STARTS),
                new TestData<>(environment, id("empty"), MAX_TICKS, 0, true)));
    }

    /** The dedicated server starts with the mod file. */
    private static void serverStartsWithTheMod(GameTestHelper helper) {
        helper.assertTrue(ModList.get().isLoaded(SchematicBrowser.MOD_ID), "The mod file must be loaded");
        helper.succeed();
    }
}
