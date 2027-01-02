package name.vantaclient.client.replay;

import java.util.stream.IntStream;

/**
 * Turns a rendered frame into the video's picture: cropped to the chosen shape, scaled to the chosen
 * size, and converted to the colours video uses, across every processor core.
 */
public final class VideoFrames {
    private VideoFrames() {}

    public record Size(int width, int height) {
        /** Bytes of one picture: a full brightness plane and two colour planes at half size. */
        public int bytes() {
            return width * height * 3 / 2;
        }
    }

    /**
     * The output size for a source frame: cropped to {@code aspect} (width over height, 0 keeps the
     * window's), then no taller than {@code maxShort} on its shorter side. Both sides are even, as video
     * encoders need.
     */
    public static Size output(int width, int height, double aspect, int maxShort) {
        double w = width;
        double h = height;
        if (aspect > 0) {
            if (w / h > aspect) w = h * aspect;
            else h = w / aspect;
        }
        double scale = maxShort > 0 ? Math.min(1, maxShort / Math.min(w, h)) : 1;
        return new Size(Math.max(2, (int) Math.round(w * scale) & ~1), Math.max(2, (int) Math.round(h * scale) & ~1));
    }

    /**
     * Converts {@code source}, four bytes a pixel in red, green, blue order, to NV12 in limited range:
     * the BT.709 colours of high definition, or BT.601 below it, which is what players expect. {@code bottomUp} is for pictures whose first row is the lowest, as the GPU hands them over.
     */
    public static void convert(byte[] source, int width, int height, boolean bottomUp, byte[] out, Size size) {
        int cropW = width;
        int cropH = height;
        if ((long) width * size.height() > (long) height * size.width()) {
            cropW = Math.max(1, (int) ((long) height * size.width() / size.height()));
        } else {
            cropH = Math.max(1, (int) ((long) width * size.height() / size.width()));
        }
        int left = (width - cropW) / 2;
        int top = (height - cropH) / 2;
        int w = size.width();
        int h = size.height();
        // The horizontal span each output pixel averages is the same on every row.
        int[] from = new int[w + 1];
        for (int x = 0; x <= w; x++) from[x] = left + (int) ((long) x * cropW / w);
        int usedH = cropH;
        int[] c = colours(h);
        IntStream.range(0, h / 2).parallel().forEach(pair -> {
            int[] first = new int[w];
            int[] second = new int[w];
            row(source, width, height, bottomUp, from, top, usedH, h, pair * 2, first);
            row(source, width, height, bottomUp, from, top, usedH, h, pair * 2 + 1, second);
            int y0 = pair * 2 * w;
            int y1 = y0 + w;
            int chroma = w * h + pair * w;
            for (int x = 0; x < w; x += 2) {
                int a = first[x];
                int b = first[x + 1];
                int e = second[x];
                int d = second[x + 1];
                out[y0 + x] = luma(c, a);
                out[y0 + x + 1] = luma(c, b);
                out[y1 + x] = luma(c, e);
                out[y1 + x + 1] = luma(c, d);
                int r = (a >> 16) + (b >> 16) + (e >> 16) + (d >> 16);
                int g = (a >> 8 & 0xFF) + (b >> 8 & 0xFF) + (e >> 8 & 0xFF) + (d >> 8 & 0xFF);
                int l = (a & 0xFF) + (b & 0xFF) + (e & 0xFF) + (d & 0xFF);
                // Sums of four pixels, so the shift is two more than the sixteen of the weights.
                out[chroma + x] = (byte) ((c[3] * r + c[4] * g + c[5] * l + (128 << 18) + (1 << 17)) >> 18);
                out[chroma + x + 1] = (byte) ((c[6] * r + c[7] * g + c[8] * l + (128 << 18) + (1 << 17)) >> 18);
            }
        });
    }

    static boolean highDefinition(int height) {
        return height >= 720;
    }

    /** Weights of red, green and blue in brightness and in the two colour samples, times 65536. */
    private static int[] colours(int height) {
        return highDefinition(height)
                ? new int[] {11966, 40254, 4064, -6596, -22189, 28785, 28785, -26145, -2640}
                : new int[] {16829, 33039, 6416, -9714, -19071, 28785, 28785, -24104, -4681};
    }

    private static byte luma(int[] c, int rgb) {
        return (byte) ((c[0] * (rgb >> 16) + c[1] * (rgb >> 8 & 0xFF) + c[2] * (rgb & 0xFF) + (16 << 16)
                + (1 << 15)) >> 16);
    }

    /** One output row as packed colours, each the average of the source pixels it covers. */
    private static void row(byte[] source, int width, int height, boolean bottomUp, int[] from, int top, int cropH,
            int outH, int y, int[] into) {
        int y0 = top + (int) ((long) y * cropH / outH);
        int y1 = Math.max(y0 + 1, top + (int) ((long) (y + 1) * cropH / outH));
        for (int x = 0; x < into.length; x++) {
            int x0 = from[x];
            int x1 = Math.max(x0 + 1, from[x + 1]);
            int r = 0;
            int g = 0;
            int b = 0;
            for (int sy = y0; sy < y1; sy++) {
                int at = ((bottomUp ? height - 1 - sy : sy) * width + x0) * 4;
                for (int sx = x0; sx < x1; sx++, at += 4) {
                    r += source[at] & 0xFF;
                    g += source[at + 1] & 0xFF;
                    b += source[at + 2] & 0xFF;
                }
            }
            int n = (y1 - y0) * (x1 - x0);
            into[x] = n == 1 ? r << 16 | g << 8 | b : r / n << 16 | g / n << 8 | b / n;
        }
    }
}
