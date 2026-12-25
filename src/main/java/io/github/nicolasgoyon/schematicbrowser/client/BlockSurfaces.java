package io.github.nicolasgoyon.schematicbrowser.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.nicolasgoyon.schematicbrowser.building.Surface;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3fc;

/**
 * Gives the surfaces of a block for the pictures of the buildings, from the models and the textures of the game.
 *
 * <p>A block with no model, for example a chest or a fluid, gets the boxes of its shape with its particle texture.
 */
final class BlockSurfaces {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int WATER = 0xB03F76E4;
    private static final int LAVA = 0xFFE05A10;
    private static final double FLUID_HEIGHT = 0.875;

    private BlockSurfaces() {
    }

    /** Gives the surfaces of a block. This method only reads data, thus a worker thread can call it. */
    static List<Surface> of(BlockState state) {
        List<Surface> result = new ArrayList<>();
        if (state.isAir()) {
            return result;
        }
        BlockStateModelSet models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        List<BlockStateModelPart> parts = new ArrayList<>();
        models.get(state).collectParts(
                BlockAndTintGetter.EMPTY, BlockPos.ZERO, state, RandomSource.create(0), parts);
        for (BlockStateModelPart part : parts) {
            for (Direction side : Direction.values()) {
                part.getQuads(side).forEach(quad -> result.add(surface(state, quad)));
            }
            part.getQuads(null).forEach(quad -> result.add(surface(state, quad)));
        }
        if (result.isEmpty() && state.getFluidState().isEmpty()) {
            TextureAtlasSprite sprite = models.getParticleMaterial(state, BlockAndTintGetter.EMPTY, BlockPos.ZERO).sprite();
            for (AABB box : state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs()) {
                addBox(result, box, (a, b) -> pixel(sprite, a, 1 - b, WHITE));
            }
        }
        if (!state.getFluidState().isEmpty()) {
            int color = state.getFluidState().is(FluidTags.LAVA) ? LAVA : WATER;
            addBox(result, new AABB(0, 0, 0, 1, FLUID_HEIGHT, 1), (a, b) -> color);
        }
        return result;
    }

    private static Surface surface(BlockState state, BakedQuad quad) {
        double[] corner = vector(quad.position(0));
        double[] sideA = minus(vector(quad.position(1)), corner);
        double[] sideB = minus(vector(quad.position(3)), corner);
        TextureAtlasSprite sprite = quad.materialInfo().sprite();
        int tint = tint(state, quad);
        double u0 = UVPair.unpackU(quad.packedUV(0));
        double v0 = UVPair.unpackV(quad.packedUV(0));
        double ua = UVPair.unpackU(quad.packedUV(1)) - u0;
        double va = UVPair.unpackV(quad.packedUV(1)) - v0;
        double ub = UVPair.unpackU(quad.packedUV(3)) - u0;
        double vb = UVPair.unpackV(quad.packedUV(3)) - v0;
        double width = sprite.getU1() - sprite.getU0();
        double height = sprite.getV1() - sprite.getV0();
        return new Surface(corner, sideA, sideB, (a, b) -> pixel(sprite,
                (u0 + ua * a + ub * b - sprite.getU0()) / width,
                (v0 + va * a + vb * b - sprite.getV0()) / height, tint));
    }

    private static int tint(BlockState state, BakedQuad quad) {
        if (!quad.materialInfo().isTinted()) {
            return WHITE;
        }
        BlockTintSource source = Minecraft.getInstance().getBlockColors()
                .getTintSource(state, quad.materialInfo().tintIndex());
        return source == null ? WHITE : source.color(state);
    }

    /** Gives a pixel of the first frame of a texture. The positions are from 0 to 1. */
    private static int pixel(TextureAtlasSprite sprite, double u, double v, int tint) {
        NativeImage image = sprite.contents().getOriginalImage();
        int width = sprite.contents().width();
        int height = sprite.contents().height();
        int argb = image.getPixel(Math.clamp((int) (u * width), 0, width - 1),
                Math.clamp((int) (v * height), 0, height - 1));
        if (tint == WHITE) {
            return argb;
        }
        int red = (argb >> 16 & 0xff) * (tint >> 16 & 0xff) / 255;
        int green = (argb >> 8 & 0xff) * (tint >> 8 & 0xff) / 255;
        int blue = (argb & 0xff) * (tint & 0xff) / 255;
        return (argb & 0xFF000000) | red << 16 | green << 8 | blue;
    }

    /** Adds the three sides of a box that the picture shows: top, south and east. */
    private static void addBox(List<Surface> result, AABB box, Surface.Texture texture) {
        double x = box.maxX - box.minX;
        double y = box.maxY - box.minY;
        double z = box.maxZ - box.minZ;
        result.add(new Surface(new double[] {box.minX, box.maxY, box.minZ}, new double[] {x, 0, 0},
                new double[] {0, 0, z}, texture));
        result.add(new Surface(new double[] {box.minX, box.minY, box.maxZ}, new double[] {x, 0, 0},
                new double[] {0, y, 0}, texture));
        result.add(new Surface(new double[] {box.maxX, box.minY, box.minZ}, new double[] {0, 0, z},
                new double[] {0, y, 0}, texture));
    }

    private static double[] vector(Vector3fc v) {
        return new double[] {v.x(), v.y(), v.z()};
    }

    private static double[] minus(double[] a, double[] b) {
        return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }
}
