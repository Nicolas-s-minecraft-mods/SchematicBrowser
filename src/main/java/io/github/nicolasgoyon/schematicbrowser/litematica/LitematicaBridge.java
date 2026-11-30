package io.github.nicolasgoyon.schematicbrowser.litematica;

import io.github.nicolasgoyon.schematicbrowser.SchematicBrowser;
import io.github.nicolasgoyon.schematicbrowser.download.SchematicFolders;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.BlockPos;

/**
 * Loads a downloaded schematic in Litematica (Forgematica) and makes a placement.
 *
 * <p>The mod has no compile dependency on Forgematica. The bridge finds the classes and the methods of Litematica by
 * reflection. When Litematica is not installed, or when its API is different, the bridge does nothing and gives a
 * result for the player. Call the methods on the client thread: Litematica is not safe for many threads.
 *
 * <p>The bridge uses these methods of Litematica:
 *
 * <ul>
 *   <li>{@code DataManager.getSchematicsBaseDirectory()}: the schematics folder, also a custom folder.
 *   <li>{@code LitematicaSchematic.createFromFile(File, String)}: reads a {@code .litematic} file.
 *   <li>{@code WorldUtils.convertSpongeSchematicToLitematicaSchematic(File, String)}: reads a {@code .schem} file.
 *   <li>{@code WorldUtils.convertStructureToLitematicaSchematic(File, String)}: reads a {@code .nbt} file.
 *   <li>{@code SchematicHolder.getInstance().addSchematic(schematic, true)}: adds the schematic to the loaded list.
 *   <li>{@code SchematicPlacement.createFor(schematic, BlockPos, String, boolean, boolean)}: makes a placement.
 *   <li>{@code DataManager.getSchematicPlacementManager()}, then {@code addSchematicPlacement(placement, true)} and
 *       {@code setSelectedSchematicPlacement(placement)}.
 * </ul>
 */
public final class LitematicaBridge {
    /** The package of the classes of Litematica. */
    public static final String DEFAULT_PACKAGE = "fi.dy.masa.litematica";

    /** Finds a class by its name. */
    @FunctionalInterface
    public interface ClassFinder {
        /** Gives the class, or throws {@link ClassNotFoundException}. */
        Class<?> find(String name) throws ClassNotFoundException;
    }

    private final Optional<Api> api;
    private final boolean installed;

    private LitematicaBridge(Optional<Api> api, boolean installed) {
        this.api = api;
        this.installed = installed;
    }

    /** Makes a bridge with the classes of the game. */
    public static LitematicaBridge create() {
        ClassLoader loader = LitematicaBridge.class.getClassLoader();
        return create(DEFAULT_PACKAGE, name -> Class.forName(name, false, loader));
    }

    /**
     * Makes a bridge with the classes of a package.
     *
     * @param root the package of the classes of Litematica
     * @param finder finds the classes
     */
    public static LitematicaBridge create(String root, ClassFinder finder) {
        Class<?> dataManager;
        try {
            dataManager = finder.find(root + ".data.DataManager");
        } catch (ClassNotFoundException | LinkageError e) {
            return new LitematicaBridge(Optional.empty(), false);
        }
        try {
            return new LitematicaBridge(Optional.of(Api.find(root, finder, dataManager)), true);
        } catch (ReflectiveOperationException | LinkageError e) {
            SchematicBrowser.LOGGER.warn("The API of Litematica is not the expected API", e);
            return new LitematicaBridge(Optional.empty(), true);
        }
    }

    /** Tells if Litematica is installed and has the expected API. */
    public boolean isAvailable() {
        return api.isPresent();
    }

    /** Tells if Litematica is installed, with or without the expected API. */
    public boolean isInstalled() {
        return installed;
    }

    /**
     * Gives the schematics folder of Litematica. With no Litematica, or on an error, it gives the folder
     * {@code schematics} of the game folder.
     */
    public Path schematicsRoot(Path gameFolder) {
        if (api.isPresent()) {
            try {
                Object dir = api.get().baseDirectory.invoke(null);
                if (dir instanceof File file) {
                    return file.toPath();
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                SchematicBrowser.LOGGER.warn("Cannot get the schematics folder of Litematica", e);
            }
        }
        return SchematicFolders.schematicsRoot(gameFolder);
    }

    /**
     * Loads a schematic file and makes a placement at a position. The placement is enabled, visible and selected.
     *
     * @param file the schematic file
     * @param origin the position of the placement, for example the position of the player
     */
    public PlacementResult place(Path file, BlockPos origin) {
        if (api.isEmpty()) {
            return installed ? PlacementResult.INCOMPATIBLE : PlacementResult.MISSING;
        }
        Api a = api.get();
        try {
            File dir = file.toAbsolutePath().getParent().toFile();
            String fileName = file.getFileName().toString();
            Method reader = readerFor(a, fileName);
            Object schematic = reader.invoke(null, dir, fileName);
            if (schematic == null) {
                return PlacementResult.LOAD_FAILED;
            }
            Object holder = a.holderInstance.invoke(null);
            a.addSchematic.invoke(holder, schematic, true);
            String name = baseName(fileName);
            Object placement = a.createFor.invoke(null, schematic, origin, name, true, true);
            Object manager = a.placementManager.invoke(null);
            a.addPlacement.invoke(manager, placement, true);
            a.selectPlacement.invoke(manager, placement);
            return PlacementResult.PLACED;
        } catch (InvocationTargetException e) {
            SchematicBrowser.LOGGER.warn("Litematica cannot load {}", file, e.getCause());
            return PlacementResult.LOAD_FAILED;
        } catch (ReflectiveOperationException | RuntimeException e) {
            SchematicBrowser.LOGGER.warn("Litematica cannot load {}", file, e);
            return PlacementResult.LOAD_FAILED;
        }
    }

    private static Method readerFor(Api a, String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".schem")) {
            return a.readSponge;
        }
        if (lower.endsWith(".nbt")) {
            return a.readStructure;
        }
        return a.readLitematic;
    }

    private static String baseName(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    /** The methods of Litematica. */
    private record Api(
            Method baseDirectory, Method placementManager, Method readLitematic, Method readSponge,
            Method readStructure, Method holderInstance, Method addSchematic, Method createFor, Method addPlacement,
            Method selectPlacement) {
        static Api find(String root, ClassFinder finder, Class<?> dataManager) throws ReflectiveOperationException {
            Class<?> schematic = finder.find(root + ".schematic.LitematicaSchematic");
            Class<?> worldUtils = finder.find(root + ".util.WorldUtils");
            Class<?> holder = finder.find(root + ".data.SchematicHolder");
            Class<?> placement = finder.find(root + ".schematic.placement.SchematicPlacement");
            Class<?> manager = finder.find(root + ".schematic.placement.SchematicPlacementManager");
            return new Api(
                    dataManager.getMethod("getSchematicsBaseDirectory"),
                    dataManager.getMethod("getSchematicPlacementManager"),
                    schematic.getMethod("createFromFile", File.class, String.class),
                    worldUtils.getMethod("convertSpongeSchematicToLitematicaSchematic", File.class, String.class),
                    worldUtils.getMethod("convertStructureToLitematicaSchematic", File.class, String.class),
                    holder.getMethod("getInstance"),
                    holder.getMethod("addSchematic", schematic, boolean.class),
                    placement.getMethod(
                            "createFor", schematic, BlockPos.class, String.class, boolean.class, boolean.class),
                    manager.getMethod("addSchematicPlacement", placement, boolean.class),
                    manager.getMethod("setSelectedSchematicPlacement", placement));
        }
    }
}
