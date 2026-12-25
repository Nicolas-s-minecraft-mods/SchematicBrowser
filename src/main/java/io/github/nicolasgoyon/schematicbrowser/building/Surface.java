package io.github.nicolasgoyon.schematicbrowser.building;

/**
 * A flat surface of a block model: a parallelogram with a texture. The positions are in blocks, from the corner of the
 * block.
 */
public final class Surface {
    /** The texture of a surface. */
    @FunctionalInterface
    public interface Texture {
        /**
         * Gives an ARGB color.
         *
         * @param a the position on the first side, from 0 to 1
         * @param b the position on the second side, from 0 to 1
         */
        int argb(double a, double b);
    }

    private static final double SMALL = 1e-9;
    private static final double EDGE = 1e-6;

    private final double[] corner;
    private final double[] normal;
    private final double[] toA;
    private final double[] toB;
    private final double light;
    private final Texture texture;

    /**
     * Makes a surface.
     *
     * @param corner the first corner
     * @param sideA the vector from the first corner along the first side
     * @param sideB the vector from the first corner along the second side
     * @param texture the texture
     */
    public Surface(double[] corner, double[] sideA, double[] sideB, Texture texture) {
        this.corner = corner.clone();
        this.normal = cross(sideA, sideB);
        this.texture = texture;
        double square = dot(normal, normal);
        // These vectors change a point on the surface into its positions on the two sides.
        this.toA = scale(cross(sideB, normal), square);
        this.toB = scale(cross(normal, sideA), square);
        this.light = light(normal, Math.sqrt(square));
    }

    /** The light of the game: the top is bright, the sides are darker, and the bottom is dark. */
    private static double light(double[] normal, double length) {
        double x = normal[0] / length;
        double y = normal[1] / length;
        double z = normal[2] / length;
        return Math.min(1, x * x * 0.6 + y * y * 1.0 + z * z * 0.8);
    }

    /** Gives the distance to the plane of the surface on a ray, or -1 when the ray does not go through the surface. */
    double distance(double[] origin, double[] direction, int[] cell) {
        double slope = dot(normal, direction);
        if (Math.abs(slope) < SMALL) {
            return -1;
        }
        double distance = 0;
        for (int axis = 0; axis < 3; axis++) {
            distance += normal[axis] * (corner[axis] + cell[axis] - origin[axis]);
        }
        distance /= slope;
        double a = position(toA, origin, direction, cell, distance);
        double b = position(toB, origin, direction, cell, distance);
        return a < -EDGE || b < -EDGE || a > 1 + EDGE || b > 1 + EDGE ? -1 : distance;
    }

    /** Gives the color at a distance on a ray, with the light. */
    int color(double[] origin, double[] direction, int[] cell, double distance) {
        int argb = texture.argb(
                Math.clamp(position(toA, origin, direction, cell, distance), 0, 1),
                Math.clamp(position(toB, origin, direction, cell, distance), 0, 1));
        int red = (int) ((argb >> 16 & 0xff) * light);
        int green = (int) ((argb >> 8 & 0xff) * light);
        int blue = (int) ((argb & 0xff) * light);
        return (argb & 0xFF000000) | red << 16 | green << 8 | blue;
    }

    private double position(double[] axisVector, double[] origin, double[] direction, int[] cell, double distance) {
        double result = 0;
        for (int axis = 0; axis < 3; axis++) {
            result += axisVector[axis] * (origin[axis] + direction[axis] * distance - cell[axis] - corner[axis]);
        }
        return result;
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[] {
            a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static double[] scale(double[] vector, double divisor) {
        return new double[] {vector[0] / divisor, vector[1] / divisor, vector[2] / divisor};
    }
}
