package name.vantaclient.client.replay;

/** Crops a rendered frame to the chosen shape and scales it to the chosen size. */
public final class VideoFrames {
    private VideoFrames() {}

    public record Size(int width, int height) {}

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

    /** Box-averages the centred part of {@code source} that has the output's shape into {@code out}. */
    public static void fit(int[] source, int width, int height, int[] out, Size size) {
        int cropW = width;
        int cropH = height;
        if ((long) width * size.height() > (long) height * size.width()) {
            cropW = (int) ((long) height * size.width() / size.height());
        } else {
            cropH = (int) ((long) width * size.height() / size.width());
        }
        cropW = Math.max(1, cropW);
        cropH = Math.max(1, cropH);
        int left = (width - cropW) / 2;
        int top = (height - cropH) / 2;
        for (int y = 0; y < size.height(); y++) {
            int y0 = top + (int) ((long) y * cropH / size.height());
            int y1 = Math.max(y0 + 1, top + (int) ((long) (y + 1) * cropH / size.height()));
            for (int x = 0; x < size.width(); x++) {
                int x0 = left + (int) ((long) x * cropW / size.width());
                int x1 = Math.max(x0 + 1, left + (int) ((long) (x + 1) * cropW / size.width()));
                int r = 0;
                int g = 0;
                int b = 0;
                for (int sy = y0; sy < y1; sy++) {
                    for (int sx = x0; sx < x1; sx++) {
                        int pixel = source[sy * width + sx];
                        r += pixel >> 16 & 0xFF;
                        g += pixel >> 8 & 0xFF;
                        b += pixel & 0xFF;
                    }
                }
                int n = (y1 - y0) * (x1 - x0);
                out[y * size.width() + x] = 0xFF000000 | r / n << 16 | g / n << 8 | b / n;
            }
        }
    }
}
