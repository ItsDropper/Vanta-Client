package name.vantaclient.client.gui.nvg;

/** Receives the recorded {@link Vg} command buffer. Implemented by the NanoVG (OpenGL) and Blaze3D renderers. */
interface VgBackend {
    void execute(int op, float[] a, int p, String text, String resource);
}
