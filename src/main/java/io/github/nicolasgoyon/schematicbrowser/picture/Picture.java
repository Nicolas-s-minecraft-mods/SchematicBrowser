package io.github.nicolasgoyon.schematicbrowser.picture;

/**
 * A decoded picture. It uses no class of the game.
 *
 * <p>The pixels are in rows, from the top left. Each pixel is an ARGB color.
 */
public final class Picture {
    private final int width;
    private final int height;
    private final int[] pixels;

    /**
     * Makes a picture.
     *
     * @param pixels the ARGB colors, in rows from the top left
     */
    public Picture(int width, int height, int[] pixels) {
        if (width < 1 || height < 1 || pixels.length != width * height) {
            throw new IllegalArgumentException("Bad picture: " + width + "x" + height);
        }
        this.width = width;
        this.height = height;
        this.pixels = pixels;
    }

    /** The width in pixels. */
    public int width() {
        return width;
    }

    /** The height in pixels. */
    public int height() {
        return height;
    }

    /** The ARGB color of a pixel. */
    public int argb(int x, int y) {
        return pixels[y * width + x];
    }

    /**
     * Makes the picture small enough for a box and keeps its proportions. Each new pixel is the average of the pixels
     * that it replaces. A picture that fits in the box stays the same.
     */
    public Picture shrinkTo(int maxWidth, int maxHeight) {
        if (width <= maxWidth && height <= maxHeight) {
            return this;
        }
        double scale = Math.min((double) maxWidth / width, (double) maxHeight / height);
        int newWidth = Math.clamp(Math.round(width * scale), 1, maxWidth);
        int newHeight = Math.clamp(Math.round(height * scale), 1, maxHeight);
        int[] result = new int[newWidth * newHeight];
        for (int y = 0; y < newHeight; y++) {
            int top = (int) ((long) y * height / newHeight);
            int bottom = Math.max(top + 1, (int) ((long) (y + 1) * height / newHeight));
            for (int x = 0; x < newWidth; x++) {
                int left = (int) ((long) x * width / newWidth);
                int right = Math.max(left + 1, (int) ((long) (x + 1) * width / newWidth));
                result[y * newWidth + x] = average(left, top, right, bottom);
            }
        }
        return new Picture(newWidth, newHeight, result);
    }

    /** The average color of an area. The alpha is the weight of each color. */
    private int average(int left, int top, int right, int bottom) {
        long alpha = 0;
        long red = 0;
        long green = 0;
        long blue = 0;
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) {
                int color = argb(x, y);
                int a = color >>> 24;
                alpha += a;
                red += (long) a * (color >> 16 & 0xff);
                green += (long) a * (color >> 8 & 0xff);
                blue += (long) a * (color & 0xff);
            }
        }
        if (alpha == 0) {
            return 0;
        }
        long count = (long) (right - left) * (bottom - top);
        return (int) (((alpha / count) << 24) | ((red / alpha) << 16) | ((green / alpha) << 8) | (blue / alpha));
    }
}
