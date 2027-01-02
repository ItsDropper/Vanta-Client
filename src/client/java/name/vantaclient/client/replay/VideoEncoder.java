package name.vantaclient.client.replay;

import java.io.IOException;

/** Writes NV12 pictures to a video file. Used from one thread. */
interface VideoEncoder {
    record Format(int width, int height, int fps, boolean high) {
        /** A bitrate that keeps the game's sharp edges, in bits a second. */
        int bitrate() {
            double perPixel = high ? 0.22 : 0.12;
            return (int) Math.max(2_000_000, Math.min(120_000_000, (double) width * height * fps * perPixel));
        }
    }

    /** The array may be reused by the caller once this returns. */
    void write(byte[] nv12) throws IOException;

    /** Completes the file. */
    void finish() throws IOException;

    /** Gives up; the file is not usable afterwards. */
    void abort();
}
