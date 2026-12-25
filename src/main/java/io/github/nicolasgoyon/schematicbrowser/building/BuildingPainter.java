package io.github.nicolasgoyon.schematicbrowser.building;

import io.github.nicolasgoyon.schematicbrowser.picture.Picture;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Draws a picture of a building. It uses the processor only, thus it can run on a worker thread.
 *
 * <p>The view comes from above, from the south-east corner, with no perspective. For each pixel, a ray goes through
 * the blocks of the building until it finds the surface of a block model.
 */
public final class BuildingPainter {
    private static final double YAW = Math.toRadians(35);
    private static final double PITCH = Math.toRadians(30);
    private static final double MARGIN = 1.04;
    private static final double EPSILON = 1e-7;
    private static final int BACKGROUND_TOP = 0xFF9CC4E8;
    private static final int BACKGROUND_BOTTOM = 0xFFDCE8F0;

    /** The models of the blocks. */
    private final Function<BlockState, List<Surface>> models;

    /** Makes a painter. The function gives the surfaces of a block, and an empty list for a block with no surface. */
    public BuildingPainter(Function<BlockState, List<Surface>> models) {
        this.models = models;
    }

    /** Draws a picture. */
    public Picture paint(Building building, int width, int height) {
        return new Ray(building, width, height).paint();
    }

    /** The state of one picture. The axes of the view are: right, up, and forward (away from the viewer). */
    private final class Ray {
        private final Building building;
        private final Surface[][] cells;
        private final int width;
        private final int height;
        private final double[] right = {Math.cos(YAW), 0, -Math.sin(YAW)};
        private final double[] forward = {
                -Math.sin(YAW) * Math.cos(PITCH), -Math.sin(PITCH), -Math.cos(YAW) * Math.cos(PITCH)};
        private final double[] up = {
                -Math.sin(YAW) * Math.sin(PITCH), Math.cos(PITCH), -Math.cos(YAW) * Math.sin(PITCH)};
        private final int[] size;

        Ray(Building building, int width, int height) {
            this.building = building;
            this.width = width;
            this.height = height;
            this.size = new int[] {building.sizeX(), building.sizeY(), building.sizeZ()};
            this.cells = cells();
        }

        private Surface[][] cells() {
            Map<BlockState, Surface[]> surfaces = new HashMap<>();
            Surface[][] result = new Surface[size[0] * size[1] * size[2]][];
            for (int y = 0; y < size[1]; y++) {
                for (int z = 0; z < size[2]; z++) {
                    for (int x = 0; x < size[0]; x++) {
                        result[(y * size[2] + z) * size[0] + x] = surfaces.computeIfAbsent(
                                building.block(x, y, z), state -> models.apply(state).toArray(Surface[]::new));
                    }
                }
            }
            return result;
        }

        Picture paint() {
            double halfWidth = 0;
            double halfHeight = 0;
            for (int axis = 0; axis < 3; axis++) {
                halfWidth += Math.abs(right[axis]) * size[axis] / 2;
                halfHeight += Math.abs(up[axis]) * size[axis] / 2;
            }
            double scale = 2 * MARGIN * Math.max(halfWidth / width, halfHeight / height);
            int[] pixels = new int[width * height];
            double[] origin = new double[3];
            double away = size[0] + size[1] + size[2];
            for (int py = 0; py < height; py++) {
                double v = (height / 2.0 - py - 0.5) * scale;
                int background = mix(BACKGROUND_TOP, BACKGROUND_BOTTOM, (double) py / height);
                for (int px = 0; px < width; px++) {
                    double u = (px + 0.5 - width / 2.0) * scale;
                    for (int axis = 0; axis < 3; axis++) {
                        origin[axis] = size[axis] / 2.0 + right[axis] * u + up[axis] * v - forward[axis] * away;
                    }
                    pixels[py * width + px] = trace(origin, background);
                }
            }
            return new Picture(width, height, pixels);
        }

        /** Follows a ray and gives its color. A translucent surface lets a part of the next color through. */
        private int trace(double[] origin, int background) {
            double enter = 0;
            double exit = Double.MAX_VALUE;
            for (int axis = 0; axis < 3; axis++) {
                // The view has no axis with a zero direction. Each direction of the view is negative.
                enter = Math.max(enter, (size[axis] - origin[axis]) / forward[axis]);
                exit = Math.min(exit, -origin[axis] / forward[axis]);
            }
            if (enter >= exit) {
                return background;
            }
            int[] cell = new int[3];
            for (int axis = 0; axis < 3; axis++) {
                cell[axis] = Math.clamp((int) Math.floor(origin[axis] + forward[axis] * (enter + EPSILON)),
                        0, size[axis] - 1);
            }
            double red = 0;
            double green = 0;
            double blue = 0;
            double rest = 1;
            while (cell[0] >= 0 && cell[1] >= 0 && cell[2] >= 0) {
                Surface[] surfaces = cells[(cell[1] * size[2] + cell[2]) * size[0] + cell[0]];
                double last = -1;
                while (surfaces.length > 0 && rest > 0.02) {
                    double nearest = Double.MAX_VALUE;
                    int color = 0;
                    for (Surface surface : surfaces) {
                        double distance = surface.distance(origin, forward, cell);
                        if (distance > last + EPSILON && distance < nearest) {
                            int hit = surface.color(origin, forward, cell, distance);
                            if (hit >>> 24 > 25) {
                                nearest = distance;
                                color = hit;
                            }
                        }
                    }
                    if (nearest == Double.MAX_VALUE) {
                        break;
                    }
                    double alpha = (color >>> 24) / 255.0 * rest;
                    red += alpha * (color >> 16 & 0xff);
                    green += alpha * (color >> 8 & 0xff);
                    blue += alpha * (color & 0xff);
                    rest -= alpha;
                    last = nearest;
                }
                if (rest <= 0.02) {
                    break;
                }
                int step = 0;
                double next = Double.MAX_VALUE;
                for (int axis = 0; axis < 3; axis++) {
                    double distance = (cell[axis] - origin[axis]) / forward[axis];
                    if (distance < next) {
                        next = distance;
                        step = axis;
                    }
                }
                cell[step]--;
            }
            red += rest * (background >> 16 & 0xff);
            green += rest * (background >> 8 & 0xff);
            blue += rest * (background & 0xff);
            return 0xFF000000 | channel(red) << 16 | channel(green) << 8 | channel(blue);
        }
    }

    private static int channel(double value) {
        return Math.clamp(Math.round(value), 0, 255);
    }

    private static int mix(int from, int to, double part) {
        int result = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            result = result << 8 | channel((from >> shift & 0xff) * (1 - part) + (to >> shift & 0xff) * part);
        }
        return result;
    }
}
