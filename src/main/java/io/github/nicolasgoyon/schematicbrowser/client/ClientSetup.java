package io.github.nicolasgoyon.schematicbrowser.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.nicolasgoyon.schematicbrowser.SchematicBrowser;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Registers the key and the button of the mod list that open the browser screen. Client only. */
public final class ClientSetup {
    /** The category of the mod in the controls. */
    private static final KeyMapping.Category CATEGORY =
            new KeyMapping.Category(Identifier.fromNamespaceAndPath(SchematicBrowser.MOD_ID, "main"));

    /** The key that opens the browser screen. The default key is B. */
    public static final KeyMapping OPEN = new KeyMapping(
            "key.schematicbrowser.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY);

    private ClientSetup() {
    }

    /** Registers the listeners. */
    public static void register(IEventBus modBus, ModContainer container) {
        modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
            event.registerCategory(CATEGORY);
            event.register(OPEN);
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> onTick());
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new BrowserScreen(parent));
    }

    private static void onTick() {
        Minecraft minecraft = Minecraft.getInstance();
        while (OPEN.consumeClick()) {
            if (minecraft.screen == null) {
                minecraft.setScreen(new BrowserScreen(null));
            }
        }
    }
}
