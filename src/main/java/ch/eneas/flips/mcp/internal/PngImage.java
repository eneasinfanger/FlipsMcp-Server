package ch.eneas.flips.mcp.internal;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

final class PngImage {
    private PngImage() {
    }

    /**
     * @param rgb   the colors of the cells, row by row
     * @param scale the width and height of a cell in pixels
     * @return a PNG with {@code cols * scale} by {@code rows * scale} pixels
     */
    static byte[] encode(int[] rgb, int cols, int rows, int scale) {
        BufferedImage image = new BufferedImage(cols * scale, rows * scale, BufferedImage.TYPE_INT_RGB);
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int color = rgb[row * cols + col];
                for (int dy = 0; dy < scale; dy++) {
                    for (int dx = 0; dx < scale; dx++) {
                        image.setRGB(col * scale + dx, row * scale + dy, color);
                    }
                }
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** The color with each of its channels multiplied by the factor. */
    static int shade(int rgb, double factor) {
        int r = Math.min(255, (int) Math.round(((rgb >> 16) & 0xFF) * factor));
        int g = Math.min(255, (int) Math.round(((rgb >> 8) & 0xFF) * factor));
        int b = Math.min(255, (int) Math.round((rgb & 0xFF) * factor));
        return (r << 16) | (g << 8) | b;
    }

    /**
     * The brightness of a column in a top-down map, like the map item: higher than its northern neighbour is
     * lighter, lower is darker, so slopes show.
     */
    static double slope(int height, int northHeight) {
        if (height > northHeight) {
            return 1.0;
        }
        return height == northHeight ? 0.86 : 0.71;
    }

    /** The brightness of water that is this many blocks deep. */
    static double depth(int blocks) {
        return Math.max(0.4, 1.0 - blocks * 0.05);
    }
}
