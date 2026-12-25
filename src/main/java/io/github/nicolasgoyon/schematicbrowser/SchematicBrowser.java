package io.github.nicolasgoyon.schematicbrowser;

import com.mojang.logging.LogUtils;
import io.github.nicolasgoyon.schematicbrowser.client.ClientSetup;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

/**
 * The Schematic Browser mod: an in-game browser of building schematics for Litematica (Forgematica).
 *
 * <p>The mod is client only. On a dedicated server, the game loads the mod file but does not make an instance of this
 * class. Thus the code of the mod never runs on a dedicated server.
 */
@Mod(value = SchematicBrowser.MOD_ID, dist = Dist.CLIENT)
public final class SchematicBrowser {
    /** The id of the mod. */
    public static final String MOD_ID = "schematicbrowser";

    public static final Logger LOGGER = LogUtils.getLogger();

    public SchematicBrowser(IEventBus modBus, ModContainer container) {
        LOGGER.debug("{} {} starts", MOD_ID, container.getModInfo().getVersion());
        ClientSetup.register(modBus, container);
    }

    /** Gives the version of the mod. */
    public static String version() {
        return ModList.get().getModContainerById(MOD_ID)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse("unknown");
    }
}
