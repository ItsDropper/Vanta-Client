package name.vantaclient.client.util;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.stream.IntStream;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/**
 * Turns a sky picture in any common layout into one full panorama (twice as wide as tall), which is
 * what the sky shader reads. Pixels are ARGB, row by row from the top. No game classes are used here.
 */
public final class SkyImage {
    public enum Layout {
        /** One picture of the whole sphere, twice as wide as tall. */
        PANORAMA("Panorama"),
        /** The 3 by 2 cube used by OptiFine skies: bottom, top, south over west, north, east. */
        OPTIFINE("OptiFine cube"),
        /** A 4 by 3 unfolded cube. */
        CROSS("Cube cross");

        private final String label;

        Layout(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        /** Works the layout out from the picture's shape. */
        public static Layout of(int width, int height) {
            float ratio = width / (float) Math.max(1, height);
            if (Math.abs(ratio - 1.5f) < 0.03f) return OPTIFINE;
            if (Math.abs(ratio - 4.0f / 3.0f) < 0.03f) return CROSS;
            return PANORAMA;
        }
    }

    /** A cube face: its cell in the picture and the directions its right and up edges point. */
    private record Face(int column, int row, int fx, int fy, int fz, int rx, int ry, int rz,
                        int ux, int uy, int uz) {}

    private static Face[] faces(Layout layout) {
        boolean optifine = layout == Layout.OPTIFINE;
        return new Face[]{
                new Face(1, 0, 0, 1, 0, 1, 0, 0, 0, 0, 1),                                  // top
                new Face(optifine ? 0 : 1, optifine ? 0 : 2, 0, -1, 0, 1, 0, 0, 0, 0, -1),  // bottom
                new Face(optifine ? 2 : 3, optifine ? 0 : 1, 0, 0, 1, -1, 0, 0, 0, 1, 0),   // south
                new Face(optifine ? 1 : 1, 1, 0, 0, -1, 1, 0, 0, 0, 1, 0),                  // north
                new Face(0, 1, -1, 0, 0, 0, 0, -1, 0, 1, 0),                                // west
                new Face(2, 1, 1, 0, 0, 0, 0, 1, 0, 1, 0),                                  // east
        };
    }

    private SkyImage() {}

    /**
     * Returns a {@code outW} by {@code outH} panorama. Its middle column looks north and turning
     * right moves right in the picture.
     */
    public static int[] toPanorama(int[] source, int width, int height, Layout layout, int outW, int outH) {
        int[] out = new int[outW * outH];
        if (layout == Layout.PANORAMA) {
            IntStream.range(0, outH).parallel().forEach(y -> {
                float sy = (y + 0.5f) * height / outH - 0.5f;
                for (int x = 0; x < outW; x++) {
                    float sx = (x + 0.5f) * width / outW - 0.5f;
                    out[y * outW + x] = sample(source, width, sx, sy, 0, 0, width, height, true);
                }
            });
            return out;
        }
        int faceW = width / (layout == Layout.OPTIFINE ? 3 : 4);
        int faceH = height / (layout == Layout.OPTIFINE ? 2 : 3);
        if (faceW < 1 || faceH < 1) return out;
        Face[] faces = faces(layout);
        float[] sin = new float[outW];
        float[] cos = new float[outW];
        for (int x = 0; x < outW; x++) {
            double angle = ((x + 0.5) / outW - 0.5) * 2.0 * Math.PI;
            sin[x] = (float) Math.sin(angle);
            cos[x] = (float) Math.cos(angle);
        }
        IntStream.range(0, outH).parallel().forEach(y -> {
            double tilt = (y + 0.5) / outH * Math.PI;
            float dy = (float) Math.cos(tilt);
            float flat = (float) Math.sin(tilt);
            for (int x = 0; x < outW; x++) {
                float dx = flat * sin[x];
                float dz = -flat * cos[x];
                Face face = null;
                float along = 0.0f;
                for (Face candidate : faces) {
                    float d = dx * candidate.fx + dy * candidate.fy + dz * candidate.fz;
                    if (d > along) {
                        along = d;
                        face = candidate;
                    }
                }
                if (face == null) continue;
                float a = (dx * face.rx + dy * face.ry + dz * face.rz) / along;
                float b = (dx * face.ux + dy * face.uy + dz * face.uz) / along;
                float sx = (a + 1.0f) * 0.5f * faceW - 0.5f;
                float sy = (1.0f - b) * 0.5f * faceH - 0.5f;
                out[y * outW + x] = sample(source, width, sx, sy, face.column * faceW, face.row * faceH,
                        faceW, faceH, false);
            }
        });
        return out;
    }

    /** Bilinear sample inside one rectangle of the picture, so that neighbouring faces never bleed in. */
    private static int sample(int[] source, int width, float x, float y, int left, int top, int w, int h,
                              boolean wrap) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        float tx = x - x0;
        float ty = y - y0;
        int xa = left + (wrap ? Math.floorMod(x0, w) : Math.max(0, Math.min(w - 1, x0)));
        int xb = left + (wrap ? Math.floorMod(x0 + 1, w) : Math.max(0, Math.min(w - 1, x0 + 1)));
        int ya = (top + Math.max(0, Math.min(h - 1, y0))) * width;
        int yb = (top + Math.max(0, Math.min(h - 1, y0 + 1))) * width;
        int p00 = source[ya + xa];
        int p10 = source[ya + xb];
        int p01 = source[yb + xa];
        int p11 = source[yb + xb];
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            float upper = ((p00 >>> shift) & 255) * (1 - tx) + ((p10 >>> shift) & 255) * tx;
            float lower = ((p01 >>> shift) & 255) * (1 - tx) + ((p11 >>> shift) & 255) * tx;
            result |= Math.round(upper * (1 - ty) + lower * ty) << shift;
        }
        return result;
    }

    /** Encodes opaque ARGB pixels as a PNG, for the small previews. */
    public static byte[] png(int[] pixels, int width, int height) {
        try {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            try (DeflaterOutputStream deflate = new DeflaterOutputStream(data, new Deflater(6))) {
                for (int y = 0; y < height; y++) {
                    deflate.write(0);
                    for (int x = 0; x < width; x++) {
                        int p = pixels[y * width + x];
                        deflate.write((p >>> 16) & 255);
                        deflate.write((p >>> 8) & 255);
                        deflate.write(p & 255);
                    }
                }
            }
            ByteArrayOutputStream file = new ByteArrayOutputStream();
            file.write(new byte[]{(byte) 137, 'P', 'N', 'G', 13, 10, 26, 10});
            ByteArrayOutputStream header = new ByteArrayOutputStream();
            DataOutputStream fields = new DataOutputStream(header);
            fields.writeInt(width);
            fields.writeInt(height);
            fields.write(new byte[]{8, 2, 0, 0, 0});
            chunk(file, "IHDR", header.toByteArray());
            chunk(file, "IDAT", data.toByteArray());
            chunk(file, "IEND", new byte[0]);
            return file.toByteArray();
        } catch (IOException impossible) {
            return new byte[0];
        }
    }

    private static void chunk(ByteArrayOutputStream file, String type, byte[] body) throws IOException {
        DataOutputStream out = new DataOutputStream(file);
        byte[] name = type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(name);
        crc.update(body);
        out.writeInt(body.length);
        out.write(name);
        out.write(body);
        out.writeInt((int) crc.getValue());
    }
}
