package name.vantaclient.client.gui.nvg;

/** Ear-clipping triangulation for the small, simple polygons Vanta draws as icons. */
final class PolyTriangulator {
    private PolyTriangulator() {}

    /** Signed area; positive when the points wind counter-clockwise in the coordinate system they are given in. */
    static float signedArea(float[] pts, int n) {
        double a = 0.0;
        for (int i = 0, j = n - 1; i < n; j = i++) {
            a += (double) pts[j * 2] * pts[i * 2 + 1] - (double) pts[i * 2] * pts[j * 2 + 1];
        }
        return (float) (a * 0.5);
    }

    /**
     * Returns triangle vertex indices (three per triangle) for the polygon, or a triangle fan when the input
     * is degenerate enough that no ear can be found.
     */
    static int[] triangulate(float[] pts, int n) {
        if (n < 3) return new int[0];
        int[] idx = new int[n];
        boolean ccw = signedArea(pts, n) > 0.0f;
        for (int i = 0; i < n; i++) idx[i] = ccw ? i : n - 1 - i;
        int[] out = new int[(n - 2) * 3];
        int count = 0;
        int remaining = n;
        int guard = 0;
        int i = 0;
        while (remaining > 3 && guard++ < n * n) {
            int prev = idx[(i + remaining - 1) % remaining];
            int cur = idx[i % remaining];
            int next = idx[(i + 1) % remaining];
            if (isEar(pts, idx, remaining, prev, cur, next)) {
                out[count++] = prev;
                out[count++] = cur;
                out[count++] = next;
                System.arraycopy(idx, i % remaining + 1, idx, i % remaining, remaining - (i % remaining) - 1);
                remaining--;
                if (i >= remaining) i = 0;
                guard = 0;
            } else {
                i = (i + 1) % remaining;
            }
        }
        if (remaining > 3) {
            // No ear found (self-touching input): fan the rest so something sensible is still drawn.
            for (int k = 1; k + 1 < remaining && count + 3 <= out.length; k++) {
                out[count++] = idx[0];
                out[count++] = idx[k];
                out[count++] = idx[k + 1];
            }
        } else if (remaining == 3) {
            out[count++] = idx[0];
            out[count++] = idx[1];
            out[count++] = idx[2];
        }
        return count == out.length ? out : java.util.Arrays.copyOf(out, count);
    }

    private static boolean isEar(float[] p, int[] idx, int remaining, int a, int b, int c) {
        float ax = p[a * 2], ay = p[a * 2 + 1], bx = p[b * 2], by = p[b * 2 + 1], cx = p[c * 2], cy = p[c * 2 + 1];
        // Counter-clockwise ordering was enforced above, so a convex corner has a positive cross product.
        float cross = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
        if (cross <= 1.0e-6f) return false;
        for (int k = 0; k < remaining; k++) {
            int v = idx[k];
            if (v == a || v == b || v == c) continue;
            if (insideTriangle(p[v * 2], p[v * 2 + 1], ax, ay, bx, by, cx, cy)) return false;
        }
        return true;
    }

    private static boolean insideTriangle(float px, float py, float ax, float ay, float bx, float by,
                                          float cx, float cy) {
        float d1 = (px - bx) * (ay - by) - (ax - bx) * (py - by);
        float d2 = (px - cx) * (by - cy) - (bx - cx) * (py - cy);
        float d3 = (px - ax) * (cy - ay) - (cx - ax) * (py - ay);
        boolean neg = d1 < 0 || d2 < 0 || d3 < 0;
        boolean pos = d1 > 0 || d2 > 0 || d3 > 0;
        return !(neg && pos);
    }
}
