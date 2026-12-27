package name.vantaclient.client.hudeditor;

import name.vantaclient.client.hud.HudText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public abstract class HudElement {

    protected float xPercent;
    protected float yPercent;

    protected float scale = 1.0f;

    private static volatile long layoutRevision;

    /** Advances whenever element sizes or visibility may have changed, so cached measurements refresh. */
    public static void advanceLayoutRevision() { layoutRevision++; }

    public static long getLayoutRevision() { return layoutRevision; }

    private long measuredLayoutRevision = Long.MIN_VALUE;
    private int measuredWidth = 1;
    private int measuredHeight = 1;

    protected final int defaultX;
    protected final int defaultY;

    public HudElement(float x, float y) {
        this.xPercent = x;
        this.yPercent = y;

        this.defaultX = 0;
        this.defaultY = 0;
    }

    public void move(int mouseX, int mouseY) {
        move(mouseX, mouseY, name.vantaclient.client.config.VantaClientPreferences.get().hudSnapToGrid);
    }

    /** Normalised horizontal position, for saving and restoring layouts. */
    public float getXPercent() { return xPercent; }

    public float getYPercent() { return yPercent; }

    /** Restores a saved position and scale without clamping or snapping. */
    public void restoreLayout(float x, float y, float savedScale) {
        xPercent = Float.isFinite(x) ? x : 0.0f;
        yPercent = Float.isFinite(y) ? y : 0.0f;
        scale = clampScale(savedScale);
    }

    /** Moves the element, optionally snapping it to the editor grid. */
    public void move(int mouseX, int mouseY, boolean snapToGrid) {
        Minecraft mc = Minecraft.getInstance();
        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        int leftOffset = scaledOffset(getHitboxLeftOffset());
        int topOffset = scaledOffset(getHitboxTopOffset());
        int maxX = Math.max(-leftOffset, screenWidth - leftOffset - getHitboxWidth());
        int maxY = Math.max(-topOffset, screenHeight - topOffset - getHitboxHeight());
        int targetX = Math.max(-leftOffset, Math.min(mouseX, maxX));
        int targetY = Math.max(-topOffset, Math.min(mouseY, maxY));

        name.vantaclient.client.config.VantaClientPreferences preferences =
                name.vantaclient.client.config.VantaClientPreferences.get();
        if (snapToGrid) {
            int grid = preferences.hudGridSize;
            targetX = Math.round(targetX / (float) grid) * grid;
            targetY = Math.round(targetY / (float) grid) * grid;
            targetX = Math.max(-leftOffset, Math.min(targetX, maxX));
            targetY = Math.max(-topOffset, Math.min(targetY, maxY));
        }

        xPercent = screenWidth <= 0 ? 0.0f : targetX / (float) screenWidth;
        yPercent = screenHeight <= 0 ? 0.0f : targetY / (float) screenHeight;
    }

    public boolean isHovered(double mouseX, double mouseY) {
        return mouseX >= getHitboxX() &&
                mouseX <= getHitboxX() + getHitboxWidth() &&
                mouseY >= getHitboxY() &&
                mouseY <= getHitboxY() + getHitboxHeight();
    }

    /** Left edge in GUI pixels. Text that has grown since it was placed is kept on screen. */
    public int getX() {
        int screen = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int x = Math.round(xPercent * screen);
        if (!usesGuiScaleCompensation()) return x;
        int left = scaledOffset(getHitboxLeftOffset());
        int overflow = x + left + getHitboxWidth() - screen;
        return overflow > 0 ? Math.max(-left, x - overflow) : x;
    }

    public int getY() {
        int screen = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int y = Math.round(yPercent * screen);
        if (!usesGuiScaleCompensation()) return y;
        int top = scaledOffset(getHitboxTopOffset());
        int overflow = y + top + getHitboxHeight() - screen;
        return overflow > 0 ? Math.max(-top, y - overflow) : y;
    }

    public float getScale() {
        return scale;
    }

    /** Whether the user has put this element on their screen. Unplaced elements are never drawn. */
    public boolean isPlaced() { return true; }

    /** Put this element on the screen, or take it off again. Persists the choice. */
    public void setPlaced(boolean placed) {}

    /**
     * Item drawn on this element's library card when it has nothing to preview without a world or
     * player (armor, totems, effects). Empty means the live preview is used.
     */
    public net.minecraft.world.item.ItemStack getLibraryIcon() { return net.minecraft.world.item.ItemStack.EMPTY; }

    private static final java.util.Map<net.minecraft.world.item.Item, net.minecraft.world.item.ItemStack> ICONS =
            new java.util.HashMap<>();

    /**
     * Item icon for the library. Minecraft 26.1 only binds item components once a world's registries are
     * loaded, so on the title screen this returns EMPTY (and is retried on a later frame).
     */
    protected static net.minecraft.world.item.ItemStack iconOf(net.minecraft.world.item.Item item) {
        net.minecraft.world.item.ItemStack cached = ICONS.get(item);
        if (cached != null) return cached;
        try {
            net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(item);
            ICONS.put(item, stack);
            return stack;
        } catch (NullPointerException componentsNotBound) {
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
    }

    /** Library group this element is listed under. */
    public String getCategory() { return "Vanta"; }

    /** Draws the element at the given GUI position and scale, regardless of whether it is placed. */
    public final void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float previewScale) {
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(x, y);
            graphics.pose().scale(previewScale);
            boolean previous = name.vantaclient.client.hud.HudPaint.preview(true);
            try {
                renderStyled(graphics);
            } finally {
                name.vantaclient.client.hud.HudPaint.preview(previous);
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    /** Human-readable label used by the HUD editor and selection inspector. */
    public String getDisplayName() {
        return getClass().getSimpleName().replace("HudElement", "")
                .replaceAll("([a-z])([A-Z])", "$1 $2");
    }

    /** Stable preference key used by the optional per-element background. */
    public String getBackgroundId() {
        return getClass().getSimpleName();
    }

    public void setScale(float value) {
        scale = clampScale(value);
    }

    protected static float clampScale(float value) {
        return Float.isFinite(value) ? Math.max(0.25f, Math.min(value, 3.0f)) : 1.0f;
    }

    /**
     * Converts Minecraft's framebuffer-to-GUI density into a HUD compensation factor.
     * A GUI scale of 2 maps two physical pixels to one GUI pixel, so custom HUD
     * geometry must use half as many GUI pixels to retain its physical size.
     */
    public static float guiScaleCompensation(int guiScale) {
        return guiScale <= 1 ? 1.0f : 1.0f / guiScale;
    }

    /** Override for editor representations of vanilla HUD parts, which Minecraft scales itself. */
    protected boolean usesGuiScaleCompensation() {
        return true;
    }

    private float effectiveScale() {
        if (!usesGuiScaleCompensation()) return scale;
        Minecraft mc = Minecraft.getInstance();
        var window = mc.getWindow();
        return scale * guiScaleCompensation(window.getGuiScale());
    }

    public int getScaledWidth() {
        return Math.max(1, Math.round(getMeasuredWidth() * effectiveScale()));
    }

    public int getScaledHeight() {
        return Math.max(1, Math.round(getMeasuredHeight() * effectiveScale()));
    }

    /**
     * Invalidate cached raw dimensions when an element changes its layout within a tick.
     * The manager's revision refreshes these measurements on the next client tick.
     */
    protected final void invalidateLayoutMeasurements() {
        measuredLayoutRevision = Long.MIN_VALUE;
    }

    private int getMeasuredWidth() {
        refreshMeasuredDimensions();
        return measuredWidth;
    }

    private int getMeasuredHeight() {
        refreshMeasuredDimensions();
        return measuredHeight;
    }

    private void refreshMeasuredDimensions() {
        long revision = layoutRevision;
        if (measuredLayoutRevision == revision) return;
        var previous = HudText.use(style());
        try {
            measuredWidth = Math.max(1, getWidth());
            measuredHeight = Math.max(1, getHeight());
        } finally {
            HudText.use(previous);
        }
        measuredLayoutRevision = revision;
    }

    /** Local-pixel expansion beyond the element's normal rendered rectangle. */
    protected int getHitboxLeftOffset() { return 0; }
    protected int getHitboxTopOffset() { return 0; }
    protected int getHitboxRightOffset() { return 0; }
    protected int getHitboxBottomOffset() { return 0; }

    private int scaledOffset(int offset) {
        return Math.round(offset * effectiveScale());
    }

    public int getHitboxX() { return getX() + scaledOffset(getHitboxLeftOffset()); }
    public int getHitboxY() { return getY() + scaledOffset(getHitboxTopOffset()); }

    public int getHitboxWidth() {
        return Math.max(1, getScaledWidth()
                + scaledOffset(getHitboxRightOffset() - getHitboxLeftOffset()));
    }

    public int getHitboxHeight() {
        return Math.max(1, getScaledHeight()
                + scaledOffset(getHitboxBottomOffset() - getHitboxTopOffset()));
    }

    /**
     * Whether this element needs to be included in the per-frame HUD render pass.
     * The manager rebuilds this list at tick rate, not during rendering.
     */
    public boolean shouldRender() {
        return true;
    }

    public final void render(GuiGraphicsExtractor graphics) {
        renderScaled(graphics);
    }

    protected abstract void renderElement(GuiGraphicsExtractor graphics);

    public abstract int getWidth();

    public abstract int getHeight();

    public void savePosition() {
    }

    /** Place this element in the center of the current GUI viewport and persist it. */
    public final void centerOnScreen() {
        Minecraft mc = Minecraft.getInstance();
        int screenWidth = Math.max(1, mc.getWindow().getGuiScaledWidth());
        int screenHeight = Math.max(1, mc.getWindow().getGuiScaledHeight());
        int targetX = Math.max(-scaledOffset(getHitboxLeftOffset()),
                (screenWidth - getHitboxWidth()) / 2 - scaledOffset(getHitboxLeftOffset()));
        int targetY = Math.max(-scaledOffset(getHitboxTopOffset()),
                (screenHeight - getHitboxHeight()) / 2 - scaledOffset(getHitboxTopOffset()));
        xPercent = targetX / (float) screenWidth;
        yPercent = targetY / (float) screenHeight;
        savePosition();
    }

    private void renderStyled(GuiGraphicsExtractor graphics) {
        var previous = HudText.use(style());
        try {
            renderElement(graphics);
        } finally {
            HudText.use(previous);
        }
    }

    private name.vantaclient.client.config.VantaClientPreferences.HudStyle style() {
        return name.vantaclient.client.config.VantaClientPreferences.get().hudStyle(getBackgroundId());
    }

    public final void renderScaled(GuiGraphicsExtractor graphics) {
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(getX(), getY());
            graphics.pose().scale(effectiveScale());
            renderStyled(graphics);
        } finally {
            graphics.pose().popMatrix();
        }
    }
}
