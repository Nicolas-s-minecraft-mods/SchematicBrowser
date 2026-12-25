package io.github.nicolasgoyon.schematicbrowser.building;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.schematicbrowser.picture.Picture;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

/** The mod reads the structures of the packs, prepares them for the player, and draws them. */
class BuildingTest {
    private static ListTag ints(int... values) {
        ListTag list = new ListTag();
        for (int value : values) {
            list.add(IntTag.valueOf(value));
        }
        return list;
    }

    private static CompoundTag block(int state, int x, int y, int z) {
        CompoundTag block = new CompoundTag();
        block.putInt("state", state);
        block.put("pos", ints(x, y, z));
        return block;
    }

    /** A structure of 2x1x2 blocks: stone, a jigsaw block that becomes oak planks, a structure void and air. */
    private static CompoundTag structure() {
        CompoundTag tag = NbtUtils.addCurrentDataVersion(new CompoundTag());
        tag.put("size", ints(2, 1, 2));
        ListTag palette = new ListTag();
        for (BlockState state : List.of(Blocks.STONE.defaultBlockState(), Blocks.JIGSAW.defaultBlockState(),
                Blocks.STRUCTURE_VOID.defaultBlockState(), Blocks.AIR.defaultBlockState())) {
            palette.add(NbtUtils.writeBlockState(state));
        }
        tag.put("palette", palette);
        CompoundTag jigsaw = block(1, 1, 0, 0);
        CompoundTag data = new CompoundTag();
        data.putString("final_state", "minecraft:oak_planks");
        jigsaw.put("nbt", data);
        ListTag blocks = new ListTag();
        blocks.add(block(0, 0, 0, 0));
        blocks.add(jigsaw);
        blocks.add(block(2, 0, 0, 1));
        blocks.add(block(3, 1, 0, 1));
        tag.put("blocks", blocks);
        ListTag entities = new ListTag();
        entities.add(new CompoundTag());
        tag.put("entities", entities);
        return tag;
    }

    private static Building read(CompoundTag tag) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        NbtIo.writeCompressed(tag, out);
        return Building.read(out.toByteArray(), DataFixers.getDataFixer());
    }

    private static void check(Building building) {
        assertEquals(2, building.sizeX());
        assertEquals(1, building.sizeY());
        // The row with the structure void and the air is empty.
        assertEquals(1, building.sizeZ());
        assertEquals(Blocks.STONE.defaultBlockState(), building.block(0, 0, 0));
        assertEquals(Blocks.OAK_PLANKS.defaultBlockState(), building.block(1, 0, 0));
    }

    @Test
    void theFileOfThePlayerHasTheFinalBlocks() throws IOException {
        Building building = read(structure());
        check(building);
        // The file of the player is also a structure, with the same blocks.
        check(Building.read(building.toBytes(), DataFixers.getDataFixer()));
    }

    @Test
    void anOldStructureGetsTheNamesOfTheGame() throws IOException {
        CompoundTag tag = structure();
        // The version 1.20.1 has the block "minecraft:grass". The game names it "minecraft:short_grass".
        tag.putInt("DataVersion", 3465);
        CompoundTag grass = new CompoundTag();
        grass.putString("Name", "minecraft:grass");
        tag.getListOrEmpty("palette").set(0, grass);
        assertEquals(Blocks.SHORT_GRASS.defaultBlockState(), read(tag).block(0, 0, 0));
    }

    @Test
    void aBadStructureIsRefused() {
        CompoundTag newer = structure();
        newer.putInt("DataVersion", 1_000_000);
        CompoundTag large = structure();
        large.put("size", ints(2, Building.MAX_SIDE + 1, 2));
        CompoundTag outside = structure();
        outside.getListOrEmpty("blocks").add(block(0, 2, 0, 0));
        CompoundTag badState = structure();
        badState.getListOrEmpty("blocks").add(block(9, 1, 0, 1));
        for (CompoundTag tag : List.of(newer, large, outside, badState, new CompoundTag())) {
            assertThrows(IOException.class, () -> read(tag));
        }
        assertThrows(IOException.class, () -> Building.read(new byte[] {1, 2, 3}, DataFixers.getDataFixer()));
    }

    /** A cube with a different color for each side that the picture shows. */
    private static List<Surface> cube(BlockState state) {
        if (state.isAir()) {
            return List.of();
        }
        double[] x = {1, 0, 0};
        double[] y = {0, 1, 0};
        double[] z = {0, 0, 1};
        return List.of(
                new Surface(new double[] {0, 1, 0}, x, z, (a, b) -> 0xFFFF0000),
                new Surface(new double[] {0, 0, 1}, x, y, (a, b) -> 0xFF00FF00),
                new Surface(new double[] {1, 0, 0}, z, y, (a, b) -> 0xFF0000FF));
    }

    @Test
    void thePictureShowsTheTopTheSouthAndTheEast() throws IOException {
        CompoundTag tag = structure();
        tag.put("size", ints(1, 1, 1));
        ListTag blocks = new ListTag();
        blocks.add(block(0, 0, 0, 0));
        tag.put("blocks", blocks);
        Picture picture = new BuildingPainter(BuildingTest::cube).paint(read(tag), 100, 100);
        // The light makes the south side and the east side darker than the top.
        assertEquals(0xFFFF0000, picture.argb(50, 30));
        assertEquals(0xFF00CC00, picture.argb(35, 65));
        assertEquals(0xFF000099, picture.argb(80, 60));
        int corner = picture.argb(0, 0);
        assertNotEquals(0xFFFF0000, corner);
        assertEquals(0xFF, corner >>> 24);
    }

    @Test
    void aTransparentPixelShowsTheSurfaceBehindIt() throws IOException {
        Picture picture = new BuildingPainter(state -> state.isAir() ? List.of() : List.of(
                new Surface(new double[] {0, 1, 0}, new double[] {1, 0, 0}, new double[] {0, 0, 1}, (a, b) -> 0),
                new Surface(new double[] {0, 0, 0}, new double[] {1, 0, 0}, new double[] {0, 0, 1},
                        (a, b) -> 0xFF123456))).paint(read(structure()), 60, 60);
        int count = 0;
        for (int y = 0; y < 60; y++) {
            for (int x = 0; x < 60; x++) {
                count += picture.argb(x, y) == 0xFF123456 ? 1 : 0;
            }
        }
        assertTrue(count > 100, "pixels: " + count);
    }
}
