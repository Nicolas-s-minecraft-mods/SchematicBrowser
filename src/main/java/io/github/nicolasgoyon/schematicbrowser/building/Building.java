package io.github.nicolasgoyon.schematicbrowser.building;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.datafixers.DataFixer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A building from a structure file of a pack.
 *
 * <p>A structure file contains data for the generation of the world. This class makes a file for the player:
 *
 * <ul>
 *   <li>It updates the structure to the data version of the game.
 *   <li>It replaces each jigsaw block with its final block.
 *   <li>It keeps the first palette only, and it removes the entities.
 *   <li>It removes the technical blocks: structure void, structure block and barrier.
 *   <li>It removes the empty blocks around the building.
 * </ul>
 */
public final class Building {
    /** The maximum length of a side, in blocks. */
    public static final int MAX_SIDE = 128;

    private static final int OLDEST_DATA_VERSION = 500;

    private final CompoundTag tag;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final BlockState[] blocks;

    private Building(CompoundTag tag, int sizeX, int sizeY, int sizeZ, BlockState[] blocks) {
        this.tag = tag;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.blocks = blocks;
    }

    /**
     * Reads a structure file, with or without the GZIP compression.
     *
     * @throws IOException if the data is not a structure, or if the structure is too large
     */
    public static Building read(byte[] data, DataFixer fixer) throws IOException {
        try {
            CompoundTag old = parse(data);
            if (NbtUtils.getDataVersion(old, OLDEST_DATA_VERSION)
                    > NbtUtils.getDataVersion(NbtUtils.addCurrentDataVersion(new CompoundTag()))) {
                throw new IOException("The structure is for a newer version of the game");
            }
            CompoundTag tag = DataFixTypes.STRUCTURE.updateToCurrentVersion(
                    fixer, old, NbtUtils.getDataVersion(old, OLDEST_DATA_VERSION));
            NbtUtils.addCurrentDataVersion(tag);
            return convert(tag);
        } catch (RuntimeException e) {
            // The parsers of the game throw different runtime exceptions for bad data.
            throw new IOException("Bad structure", e);
        }
    }

    private static CompoundTag parse(byte[] data) throws IOException {
        boolean gzip = data.length > 1 && (data[0] & 0xff) == 0x1f && (data[1] & 0xff) == 0x8b;
        ByteArrayInputStream in = new ByteArrayInputStream(data);
        return gzip
                ? NbtIo.readCompressed(in, NbtAccounter.uncompressedQuota())
                : NbtIo.read(new DataInputStream(in), NbtAccounter.uncompressedQuota());
    }

    private static Building convert(CompoundTag tag) throws IOException {
        ListTag size = tag.getListOrEmpty("size");
        int x = size.getIntOr(0, 0);
        int y = size.getIntOr(1, 0);
        int z = size.getIntOr(2, 0);
        if (Math.min(x, Math.min(y, z)) < 1 || Math.max(x, Math.max(y, z)) > MAX_SIDE) {
            throw new IOException("Bad size: " + x + "x" + y + "x" + z);
        }
        ListTag palette = tag.getList("palette").orElseGet(() -> tag.getListOrEmpty("palettes").getListOrEmpty(0));
        List<BlockState> states = new ArrayList<>();
        for (int i = 0; i < palette.size(); i++) {
            states.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK, palette.getCompoundOrEmpty(i)));
        }
        BlockState[] blocks = new BlockState[x * y * z];
        Arrays.fill(blocks, Blocks.AIR.defaultBlockState());
        ListTag result = new ListTag();
        ListTag list = tag.getListOrEmpty("blocks");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag block = list.getCompoundOrEmpty(i);
            BlockState state = states.get(block.getIntOr("state", -1));
            if (state.is(Blocks.JIGSAW)) {
                state = finalState(block.getCompoundOrEmpty("nbt"));
                block.remove("nbt");
                int index = states.indexOf(state);
                if (index < 0) {
                    index = states.size();
                    states.add(state);
                    palette.add(NbtUtils.writeBlockState(state));
                }
                block.putInt("state", index);
            }
            if (state.is(Blocks.STRUCTURE_VOID) || state.is(Blocks.STRUCTURE_BLOCK) || state.is(Blocks.BARRIER)) {
                continue;
            }
            ListTag position = block.getListOrEmpty("pos");
            int bx = position.getIntOr(0, -1);
            int by = position.getIntOr(1, -1);
            int bz = position.getIntOr(2, -1);
            if (bx < 0 || by < 0 || bz < 0 || bx >= x || by >= y || bz >= z) {
                throw new IOException("Bad position");
            }
            blocks[(by * z + bz) * x + bx] = state;
            result.add(block);
        }
        tag.put("palette", palette);
        tag.remove("palettes");
        tag.put("entities", new ListTag());
        return crop(tag, result, new Building(tag, x, y, z, blocks));
    }

    /** Removes the empty blocks around a building. */
    private static Building crop(CompoundTag tag, ListTag list, Building full) throws IOException {
        int[] from = {full.sizeX, full.sizeY, full.sizeZ};
        int[] to = {0, 0, 0};
        for (int y = 0; y < full.sizeY; y++) {
            for (int z = 0; z < full.sizeZ; z++) {
                for (int x = 0; x < full.sizeX; x++) {
                    if (!full.block(x, y, z).isAir()) {
                        int[] position = {x, y, z};
                        for (int axis = 0; axis < 3; axis++) {
                            from[axis] = Math.min(from[axis], position[axis]);
                            to[axis] = Math.max(to[axis], position[axis] + 1);
                        }
                    }
                }
            }
        }
        int[] size = {to[0] - from[0], to[1] - from[1], to[2] - from[2]};
        if (size[0] < 1) {
            throw new IOException("The structure is empty");
        }
        BlockState[] blocks = new BlockState[size[0] * size[1] * size[2]];
        for (int y = 0; y < size[1]; y++) {
            for (int z = 0; z < size[2]; z++) {
                for (int x = 0; x < size[0]; x++) {
                    blocks[(y * size[2] + z) * size[0] + x] = full.block(x + from[0], y + from[1], z + from[2]);
                }
            }
        }
        ListTag kept = new ListTag();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag block = list.getCompoundOrEmpty(i);
            ListTag old = block.getListOrEmpty("pos");
            int[] position = new int[3];
            boolean inside = true;
            for (int axis = 0; axis < 3; axis++) {
                position[axis] = old.getIntOr(axis, 0) - from[axis];
                inside &= position[axis] >= 0 && position[axis] < size[axis];
            }
            if (inside) {
                block.put("pos", ints(position));
                kept.add(block);
            }
        }
        tag.put("blocks", kept);
        tag.put("size", ints(size));
        return new Building(tag, size[0], size[1], size[2], blocks);
    }

    private static ListTag ints(int... values) {
        ListTag list = new ListTag();
        for (int value : values) {
            list.add(IntTag.valueOf(value));
        }
        return list;
    }

    private static BlockState finalState(CompoundTag jigsaw) {
        try {
            return BlockStateParser.parseForBlock(
                    BuiltInRegistries.BLOCK, jigsaw.getStringOr("final_state", "minecraft:air"), true).blockState();
        } catch (CommandSyntaxException e) {
            return Blocks.AIR.defaultBlockState();
        }
    }

    /** Gives the content of the file for the player: a structure file with the GZIP compression. */
    public byte[] toBytes() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        NbtIo.writeCompressed(tag, out);
        return out.toByteArray();
    }

    /** The size on the axis x. */
    public int sizeX() {
        return sizeX;
    }

    /** The height. */
    public int sizeY() {
        return sizeY;
    }

    /** The size on the axis z. */
    public int sizeZ() {
        return sizeZ;
    }

    /** The block at a position in the building. */
    public BlockState block(int x, int y, int z) {
        return blocks[(y * sizeZ + z) * sizeX + x];
    }
}
