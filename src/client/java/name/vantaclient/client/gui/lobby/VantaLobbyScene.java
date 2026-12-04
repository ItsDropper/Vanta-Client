package name.vantaclient.client.gui.lobby;

/**
 * Owns the title lobby's transient scene state and frame clock.
 *
 * It is intentionally independent from Screen and Minecraft world ownership,
 * so the scene can later be backed by a dedicated ClientLevel without coupling
 * camera behavior to the menu widgets.
 */
public final class VantaLobbyScene {
    private static final VantaLobbyCamera CAMERA = new VantaLobbyCamera();

    private static long openedAtNanos;
    private static long cameraStartedAtNanos;
    private static long lastFrameNanos;
    private static boolean initialized;

    private VantaLobbyScene() {}

    public static void begin() {
        openedAtNanos = System.nanoTime();
        cameraStartedAtNanos = openedAtNanos;
        lastFrameNanos = openedAtNanos;
        CAMERA.reset();
        restoreSavedView();
        initialized = true;
    }

    public static void update(int mouseX, int mouseY, int width, int height) {
        long now = System.nanoTime();
        if (!initialized) {
            begin();
            now = System.nanoTime();
        }

        float deltaSeconds = lastFrameNanos == 0L
                ? 0.0f : (now - lastFrameNanos) / 1_000_000_000.0f;
        lastFrameNanos = now;
        double cameraElapsedSeconds = Math.max(0L, now - cameraStartedAtNanos) / 1_000_000_000.0;
        boolean animationsEnabled = name.vantaclient.client.config.VantaClientPreferences.get().animations;
        CAMERA.update(mouseX, mouseY, width, height, deltaSeconds, cameraElapsedSeconds, animationsEnabled);
    }

    private static boolean panning;
    private static int lastPanX, lastPanY;

    private static void restoreSavedView() {
        var prefs = name.vantaclient.client.config.VantaClientPreferences.get();
        CAMERA.restoreUser(prefs.lobbySpin, prefs.lobbyZoom);
    }

    private static void saveView() {
        var prefs = name.vantaclient.client.config.VantaClientPreferences.get();
        float spin = CAMERA.userSpin();
        float zoom = CAMERA.userZoom();
        if (spin == prefs.lobbySpin && zoom == prefs.lobbyZoom) return;
        prefs.lobbySpin = spin;
        prefs.lobbyZoom = zoom;
        name.vantaclient.client.config.VantaClientPreferences.save();
    }

    /** Right-drag slides the camera. */
    public static void interactRight(boolean rightDown, boolean overInterface, int mouseX, int mouseY) {
        if (!name.vantaclient.client.config.VantaClientPreferences.get().animations) {
            panning = false;
            return;
        }
        if (rightDown && !panning && !overInterface) {
            panning = true;
            lastPanX = mouseX;
            lastPanY = mouseY;
        }
        if (panning && rightDown) {
            CAMERA.panBy(-(mouseX - lastPanX) * 0.02f, (mouseY - lastPanY) * 0.02f);
            lastPanX = mouseX;
            lastPanY = mouseY;
        }
        if (!rightDown) panning = false;
    }

    private static boolean dragging;
    private static boolean wasPressed;
    private static int lastDragX;
    private static long lastPressMillis;
    private static int lastPressX;
    private static int lastPressY;

    /**
     * Pointer interaction with the scene itself: drag on empty space to turn the character,
     * double-click to put everything back. {@code overInterface} is true while the pointer is on
     * a control or a modal prompt is open, so interface clicks never move the scene.
     */
    public static void interact(boolean leftDown, boolean overInterface, int mouseX, int mouseY) {
        if (!name.vantaclient.client.config.VantaClientPreferences.get().animations) {
            dragging = false;
            wasPressed = leftDown;
            return;
        }
        if (leftDown && !wasPressed && !overInterface) {
            long now = System.currentTimeMillis();
            boolean doubleClick = now - lastPressMillis < 320L
                    && Math.abs(mouseX - lastPressX) < 6 && Math.abs(mouseY - lastPressY) < 6;
            lastPressMillis = doubleClick ? 0L : now;
            lastPressX = mouseX;
            lastPressY = mouseY;
            if (doubleClick) {
                CAMERA.resetUser();
                saveView();
            } else {
                dragging = true;
                lastDragX = mouseX;
            }
        }
        if (dragging && leftDown) {
            CAMERA.spinBy((mouseX - lastDragX) * 0.9f);
            lastDragX = mouseX;
        }
        if (!leftDown) {
            if (dragging) saveView();
            dragging = false;
        }
        wasPressed = leftDown;
    }

    /** Scroll over empty scene space moves the camera in or out. */
    public static void scroll(double amount) {
        if (!name.vantaclient.client.config.VantaClientPreferences.get().animations) return;
        CAMERA.zoomBy((float) -amount * 0.6f);
        saveView();
    }

    public static VantaLobbyCamera camera() {
        return CAMERA;
    }

    /**
     * Restarts only the camera choreography after the generated world has been built.
     * The UI entrance clock is deliberately preserved so an already-visible menu does not replay.
     */
    public static void restartCameraIntro() {
        cameraStartedAtNanos = System.nanoTime();
        CAMERA.reset();
        restoreSavedView();
        initialized = true;
    }

    public static long cameraElapsedMillis() {
        if (!initialized) return 0L;
        return Math.max(0L, (System.nanoTime() - cameraStartedAtNanos) / 1_000_000L);
    }

    public static long elapsedMillis() {
        if (!initialized) return 0L;
        return Math.max(0L, (System.nanoTime() - openedAtNanos) / 1_000_000L);
    }
}
