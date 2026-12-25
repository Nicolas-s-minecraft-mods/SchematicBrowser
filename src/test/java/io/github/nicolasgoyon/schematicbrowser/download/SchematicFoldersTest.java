package io.github.nicolasgoyon.schematicbrowser.download;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SchematicFoldersTest {
    @TempDir
    Path game;

    @Test
    void theRootIsTheSchematicsFolderOfTheGame() {
        assertEquals(game.resolve("schematics"), SchematicFolders.schematicsRoot(game));
    }

    @Test
    void theTargetIsInTheFolderOfTheSource() throws Exception {
        Path root = SchematicFolders.schematicsRoot(game);
        Path target = SchematicFolders.target(root, "test", "../../evil", SchematicFormat.SCHEM);
        assertEquals(root.toAbsolutePath().normalize().resolve("test").resolve("evil.schem"), target);
    }

    @Test
    void refusesAnUnsafeSourceId() {
        Path root = SchematicFolders.schematicsRoot(game);
        assertEquals(DownloadError.BAD_TARGET,
                assertThrows(DownloadException.class, () -> SchematicFolders.sourceFolder(root, "..")).error());
    }

    @Test
    void findsAFreeName() throws Exception {
        Path a = game.resolve("a.nbt");
        assertEquals(a, SchematicFolders.freePath(a));
        Files.writeString(a, "x");
        assertEquals(game.resolve("a_2.nbt"), SchematicFolders.freePath(a));
        Files.writeString(game.resolve("a_2.nbt"), "x");
        assertEquals(game.resolve("a_3.nbt"), SchematicFolders.freePath(a));
    }
}
