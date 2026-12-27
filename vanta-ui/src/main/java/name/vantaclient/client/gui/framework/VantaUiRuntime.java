package name.vantaclient.client.gui.framework;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import name.vantaclient.client.gui.compose.interaction.VantaInteractionController;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/** Owns one screen's retained node tree, focus, pointer capture and layout bounds. */
public final class VantaUiRuntime {
    /** Immutable layout result expressed in the runtime's design coordinate space. */
    public record ViewportLayout(float effectiveScale, int layoutWidth, int layoutHeight,
                                 int x, int y, int width, int height) {
        public boolean fits(int screenWidth, int screenHeight) {
            float left = screenWidth * 0.5f + (x - screenWidth * 0.5f) * effectiveScale;
            float top = screenHeight * 0.5f + (y - screenHeight * 0.5f) * effectiveScale;
            float right = left + width * effectiveScale;
            float bottom = top + height * effectiveScale;
            return left >= -0.51f && top >= -0.51f
                    && right <= screenWidth + 0.51f && bottom <= screenHeight + 0.51f;
        }
    }

    /** Computes a centered viewport while keeping GUI, design and framebuffer units separate. */
    public static ViewportLayout calculateViewportLayout(int screenWidth, int screenHeight,
                                                          float guiScale, float preferredScale,
                                                          float zoom, int maximumWidth,
                                                          int maximumHeight) {
        int safeWidth = Math.max(0, screenWidth);
        int safeHeight = Math.max(0, screenHeight);
        float safeGuiScale = Float.isFinite(guiScale) && guiScale >= 1.0f ? guiScale : 1.0f;
        float safePreferredScale = Float.isFinite(preferredScale)
                ? Math.max(0.8f, Math.min(1.2f, preferredScale)) : 1.0f;
        float safeZoom = Float.isFinite(zoom) ? Math.max(0.5f, Math.min(3.0f, zoom)) : 1.0f;
        float effectiveScale = safePreferredScale * safeZoom / safeGuiScale;
        int layoutWidth = Math.max(0, Math.round(safeWidth / effectiveScale));
        int layoutHeight = Math.max(0, Math.round(safeHeight / effectiveScale));
        int marginX = Math.max(1, Math.round(layoutWidth * 0.025f));
        int marginY = Math.max(1, Math.round(layoutHeight * 0.035f));
        int maxWidth = maximumWidth > 0 ? maximumWidth : Integer.MAX_VALUE;
        int maxHeight = maximumHeight > 0 ? maximumHeight : Integer.MAX_VALUE;
        int arrangedWidth = Math.min(Math.max(0, layoutWidth - marginX * 2), maxWidth);
        int arrangedHeight = Math.min(Math.max(0, layoutHeight - marginY * 2), maxHeight);
        int left = Math.round((safeWidth - arrangedWidth) * 0.5f);
        int top = Math.round((safeHeight - arrangedHeight) * 0.5f);
        return new ViewportLayout(effectiveScale, layoutWidth, layoutHeight,
                left, top, arrangedWidth, arrangedHeight);
    }
    private final VantaUiNode root;
    private final VantaUiTheme theme = new VantaUiTheme();

    private final VantaInteractionController interactions;
    private final List<AutoCloseable> stateSubscriptions = new ArrayList<>();
    private final AtomicLong invalidationRevision = new AtomicLong();
    private final AtomicLong layoutInvalidationRevision = new AtomicLong();
    private long appliedLayoutInvalidationRevision;
    private volatile long renderedRevision = -1L;
    private VantaUiNode hovered;
    private VantaUiNode pendingFocusReveal;
    private int lastHitTestX = Integer.MIN_VALUE;
    private int lastHitTestY = Integer.MIN_VALUE;
    private int lastWidth = -1;
    private int lastHeight = -1;
    private int viewportWidth = -1;
    private int viewportHeight = -1;
    private long lastFrameNanos;
    private long lastUiRenderNanos;
    private long averageUiRenderNanos;
    private float preferredScale = 1.0f;
    private float uiScale = 1.0f;
    private float zoom = 1.0f;
    private int maxViewportWidth = Integer.MAX_VALUE;
    private int maxViewportHeight = Integer.MAX_VALUE;
    private long lastScrollNanos = System.nanoTime();
    private long introStartNanos = 0L;

    private static final float DESIGN_WIDTH = 640.0f;
    private static final float DESIGN_HEIGHT = 360.0f;

    private boolean vector;

    /** Renders this surface through NanoVG when it is available (falls back to GuiGraphicsExtractor otherwise). */
    public void setVector(boolean value) {
        vector = value;
    }

    public void layout(Font font, int screenWidth, int screenHeight) {
        if (!vector) {
            layout0(font, screenWidth, screenHeight);
            return;
        }
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            layout0(font, screenWidth, screenHeight);
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
    }

    // Run with -Dvanta.uiProfile=true to log how long recording one UI frame takes.
    private static final boolean PROFILE = Boolean.getBoolean("vanta.uiProfile");
    private long profileWindowStart;
    private long profileNanos;
    private int profileFrames;

    public void render(GuiGraphicsExtractor graphics, Font font, int screenWidth, int screenHeight,
                       int mouseX, int mouseY) {
        if (!PROFILE) {
            renderFrame(graphics, font, screenWidth, screenHeight, mouseX, mouseY);
            return;
        }
        long start = System.nanoTime();
        renderFrame(graphics, font, screenWidth, screenHeight, mouseX, mouseY);
        long end = System.nanoTime();
        profileNanos += end - start;
        profileFrames++;
        if (profileWindowStart == 0) profileWindowStart = end;
        if (end - profileWindowStart >= 5_000_000_000L) {
            System.out.printf("[vanta-ui] %d frames, %.3f ms average record time per frame%n",
                    profileFrames, profileNanos / 1_000_000.0 / profileFrames);
            profileWindowStart = end;
            profileNanos = 0;
            profileFrames = 0;
        }
    }

    private void renderFrame(GuiGraphicsExtractor graphics, Font font, int screenWidth, int screenHeight,
                             int mouseX, int mouseY) {
        if (!vector) {
            render0(graphics, font, screenWidth, screenHeight, mouseX, mouseY);
            return;
        }
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            render0(graphics, font, screenWidth, screenHeight, mouseX, mouseY);
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
    }

    public void tick() {
        if (!vector) {
            tick0();
            return;
        }
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            tick0();
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, Font font) {
        if (!vector) return mouseClicked0(mouseX, mouseY, button, font);
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            return mouseClicked0(mouseX, mouseY, button, font);
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button) {
        if (!vector) return mouseDragged0(mouseX, mouseY, button);
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            return mouseDragged0(mouseX, mouseY, button);
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
    }

    public boolean mouseReleased(int button) {
        if (!vector) return mouseReleased0(button);
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            return mouseReleased0(button);
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (!vector) return mouseScrolled0(mouseX, mouseY, amount);
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            return mouseScrolled0(mouseX, mouseY, amount);
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
    }

    public boolean keyPressed(int keyCode, boolean shiftDown) {
        if (!vector) return keyPressed0(keyCode, shiftDown);
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            return keyPressed0(keyCode, shiftDown);
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
    }

    public boolean charTyped(int codepoint) {
        if (!vector) return charTyped0(codepoint);
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            return charTyped0(codepoint);
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
    }

    /** True while a text field holds keyboard focus, so screens must not redirect typing. */
    public boolean textInputFocused() {
        VantaUiNode focused = interactions.focused();
        return focused != null && focused.isTextInput();
    }

    public VantaUiRuntime(VantaUiNode root) {
        if (root == null) throw new IllegalArgumentException("Root node cannot be null.");
        this.root = root;
        this.interactions = new VantaInteractionController(root);
        List<VantaUiNode.StateBinding> bindings = new ArrayList<>();
        root.collectStateBindings(bindings);
        for (VantaUiNode.StateBinding binding : bindings) {
            stateSubscriptions.add(binding.state().subscribe(ignored -> {
                invalidateRender();
                if (binding.affectsLayout()) layoutInvalidationRevision.incrementAndGet();
            }));
        }
    }

    /** Sets the user's preferred physical UI scale, independent of Minecraft's GUI scale. */
    public void setScale(float scale) {
        float bounded = Float.isFinite(scale) ? Math.max(0.8f, Math.min(1.2f, scale)) : 1.0f;
        if (Float.compare(preferredScale, bounded) == 0) return;
        preferredScale = bounded;
        invalidateLayout();
    }

    /**
     * Extra multiplier on top of the preferred scale, used by full-window menus that size
     * themselves to the window instead of staying a fixed number of physical pixels.
     */
    public void setZoom(float value) {
        float bounded = Float.isFinite(value) ? Math.max(0.5f, Math.min(3.0f, value)) : 1.0f;
        if (Float.compare(zoom, bounded) == 0) return;
        zoom = bounded;
        invalidateLayout();
    }

    /** Uniform scale needed to fit the reference design viewport in a screen. */
    public static float viewportFitScale(int screenWidth, int screenHeight) {
        if (screenWidth <= 0 || screenHeight <= 0) return 1.0f;
        return Math.min(screenWidth / DESIGN_WIDTH, screenHeight / DESIGN_HEIGHT);
    }

    /** Width of Minecraft's actual GUI coordinate viewport (not framebuffer pixels). */
    public static float designWidth(int screenWidth, int screenHeight) {
        return Math.max(0, screenWidth);
    }

    /** Height of Minecraft's actual GUI coordinate viewport (not framebuffer pixels). */
    public static float designHeight(int screenWidth, int screenHeight) {
        return Math.max(0, screenHeight);
    }

    /**
     * Bounds this runtime's centered layout in physical-pixel-equivalent design units.
     * The content remains responsive to the actual Minecraft GUI coordinate viewport,
     * while this limit prevents large framebuffer resolutions from stretching a menu
     * across the entire display.
     */
    public void setMaxViewportSize(int maximumWidth, int maximumHeight) {
        int boundedWidth = maximumWidth > 0 ? maximumWidth : Integer.MAX_VALUE;
        int boundedHeight = maximumHeight > 0 ? maximumHeight : Integer.MAX_VALUE;
        if (maxViewportWidth == boundedWidth && maxViewportHeight == boundedHeight) return;
        maxViewportWidth = boundedWidth;
        maxViewportHeight = boundedHeight;
        invalidateLayout();
    }

    private static float minecraftGuiScale() {
        double scale = Minecraft.getInstance().getWindow().getGuiScale();
        return Double.isFinite(scale) && scale >= 1.0 ? (float) scale : 1.0f;
    }

    /** Marks measurements and placement dirty after content or size constraints change. */
    public void invalidateLayout() {
        layoutInvalidationRevision.incrementAndGet();
        lastWidth = -1;
        invalidateRender();
    }

    /** Marks the component tree's visual output stale after an external state change. */
    public void invalidateRender() {
        invalidationRevision.incrementAndGet();
    }

    /** Monotonic revision used by screen hosts and tests to observe UI state changes. */
    public long invalidationRevision() {
        return invalidationRevision.get();
    }

    /** Monotonic layout invalidation revision, including externally observed state writes. */
    public long layoutInvalidationRevision() {
        return layoutInvalidationRevision.get();
    }

    /** True when a state write or handled interaction occurred after the last render. */
    public boolean isRenderDirty() {
        return renderedRevision != invalidationRevision.get();
    }

    /** Read-only semantic root shared by every retained-mode screen. */
    public VantaUiComponent componentTree() {
        return root;
    }

    /** Currently focused component, if any, for narration and accessibility adapters. */
    public VantaUiComponent focusedComponent() {
        return interactions.focused();
    }

    private void layout0(Font font, int screenWidth, int screenHeight) {
        long requestedLayoutRevision = layoutInvalidationRevision.get();
        if (requestedLayoutRevision != appliedLayoutInvalidationRevision) {
            lastWidth = -1;
            appliedLayoutInvalidationRevision = requestedLayoutRevision;
        }
        // Screen dimensions are already divided by Minecraft's GUI scale.
        // Compensate here so a 16px design control remains 16 physical pixels
        // at GUI scales 1–4 instead of growing with the vanilla coordinate scale.
        ViewportLayout viewport = calculateViewportLayout(screenWidth, screenHeight,
                minecraftGuiScale(), preferredScale, zoom, maxViewportWidth, maxViewportHeight);
        if (Float.compare(uiScale, viewport.effectiveScale()) != 0) {
            uiScale = viewport.effectiveScale();
            lastWidth = -1;
        }
        name.vantaclient.client.gui.compose.typography.VantaTypography.setDeviceScale(
                viewport.effectiveScale() * minecraftGuiScale());
        if (screenWidth == lastWidth && screenHeight == lastHeight) return;
        lastWidth = screenWidth;
        lastHeight = screenHeight;
        viewportWidth = screenWidth;
        viewportHeight = screenHeight;
        root.arrange(viewport.x(), viewport.y(), viewport.width(), viewport.height(), font);
        clearFocusIfDetached();
    }

    private void render0(GuiGraphicsExtractor graphics, Font font, int screenWidth, int screenHeight,
                       int mouseX, int mouseY) {
        long frameRevision = invalidationRevision.get();
        int previousWidth = lastWidth;
        int previousHeight = lastHeight;
        float previousScale = uiScale;
        long scrollNow = System.nanoTime();
        float scrollDelta = Math.min(0.05f, (scrollNow - lastScrollNanos) / 1_000_000_000.0f);
        lastScrollNanos = scrollNow;
        float scrollFactor = theme.animationsEnabled() ? 1.0f - (float) Math.exp(-scrollDelta * 18.0f) : 1.0f;
        advanceScrollAnimations(scrollFactor);
        layout(font, screenWidth, screenHeight);
        boolean layoutChanged = previousWidth != lastWidth || previousHeight != lastHeight
                || Float.compare(previousScale, uiScale) != 0;
        if (pendingFocusReveal != null) {
            root.revealDescendant(pendingFocusReveal, pendingFocusReveal.height());
            pendingFocusReveal = null;
            lastWidth = -1;
            layout(font, screenWidth, screenHeight);
            layoutChanged = true;
        }
        long now = System.nanoTime();
        float deltaSeconds = VantaUiMotion.frameDeltaSeconds(lastFrameNanos, now);
        lastFrameNanos = now;
        float offsetX = screenWidth * 0.5f * (1.0f - uiScale);
        float offsetY = screenHeight * 0.5f * (1.0f - uiScale);
        int layoutWidth = Math.max(0, Math.round(screenWidth / uiScale));
        int layoutHeight = Math.max(0, Math.round(screenHeight / uiScale));
        int logicalMouseX = Math.round((mouseX - offsetX) / uiScale);
        int logicalMouseY = Math.round((mouseY - offsetY) / uiScale);

        // Only the previous hover target can be hovered. Clearing the entire retained
        // tree every frame was redundant O(n) traversal on large mods/keybind pages.
        if (layoutChanged || logicalMouseX != lastHitTestX || logicalMouseY != lastHitTestY) {
            if (hovered != null) hovered.setHovered(false);
            hovered = root.hitTest(logicalMouseX, logicalMouseY);
            if (hovered != null) hovered.setHovered(true);
            lastHitTestX = logicalMouseX;
            lastHitTestY = logicalMouseY;
        }
        boolean animationsEnabled = theme.animationsEnabled();
        float hoverFactor = VantaUiMotion.interpolationFactor(
                VantaUiTheme.HOVER_RATE, deltaSeconds, animationsEnabled);
        float toggleFactor = VantaUiMotion.interpolationFactor(
                VantaUiTheme.TOGGLE_RATE, deltaSeconds, animationsEnabled);
        root.animate(animationsEnabled, hoverFactor, toggleFactor, deltaSeconds);

        theme.refreshComposeTheme();
        long renderStart = System.nanoTime();
        name.vantaclient.client.gui.nvg.Vg.scissor(graphics, 0, 0, screenWidth, screenHeight);
        graphics.pose().pushMatrix();
        if (animationsEnabled) {
            // Settle-in on first show: a short ease-out from 97% so screens never pop in.
            if (introStartNanos == 0L) introStartNanos = System.nanoTime();
            float t = Math.min(1.0f, (System.nanoTime() - introStartNanos) / 180_000_000.0f);
            float eased = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
            float introScale = 0.97f + 0.03f * eased;
            if (introScale < 0.9999f) {
                graphics.pose().translate(screenWidth * 0.5f, screenHeight * 0.5f);
                graphics.pose().scale(introScale, introScale);
                graphics.pose().translate(-screenWidth * 0.5f, -screenHeight * 0.5f);
            }
        }
        graphics.pose().translate(offsetX, offsetY);
        graphics.pose().scale(uiScale, uiScale);
        try {
            root.render(graphics, font, theme, logicalMouseX, logicalMouseY);
            root.renderDropdownPopup(graphics, font, theme,
                    logicalMouseX, logicalMouseY, layoutWidth, layoutHeight);
            renderTooltip(graphics, font, layoutWidth, layoutHeight);
        } finally {
            graphics.pose().popMatrix();
            name.vantaclient.client.gui.nvg.Vg.scissorEnd(graphics);
        }
        lastUiRenderNanos = Math.max(0L, System.nanoTime() - renderStart);
        averageUiRenderNanos = averageUiRenderNanos == 0L
                ? lastUiRenderNanos
                : averageUiRenderNanos + (lastUiRenderNanos - averageUiRenderNanos) / 8L;
        renderedRevision = frameRevision;
    }

    /** Last CPU-side UI command submission duration; excludes GPU completion. */
    public long lastUiRenderNanos() {
        return lastUiRenderNanos;
    }

    /** Smoothed CPU-side UI command submission duration; excludes GPU completion. */
    public long averageUiRenderNanos() {
        return averageUiRenderNanos;
    }

    /** Returns the current floating dropdown bounds in logical GUI coordinates, if open. */
    public VantaUiNode.DropdownPopupBounds dropdownPopupBounds() {
        return root.dropdownPopupBounds(logicalViewportWidth(), logicalViewportHeight());
    }

    private int logicalViewportWidth() {
        return Math.max(1, Math.round(viewportWidth / uiScale));
    }

    private int logicalViewportHeight() {
        return Math.max(1, Math.round(viewportHeight / uiScale));
    }

    /**
     * Advances eased scroll targets by a normalized animation factor. Exposed so
     * deterministic interaction tests can advance the production animation without
     * manufacturing a render frame or depending on wall-clock timing.
     */
    public boolean advanceScrollAnimations(float factor) {
        float boundedFactor = Float.isFinite(factor) ? Math.max(0.0f, Math.min(1.0f, factor)) : 1.0f;
        if (!root.stepScroll(boundedFactor)) return false;
        lastWidth = -1;
        invalidateRender();
        return true;
    }

    /** Converts retained logical coordinates to the exact screen coordinates accepted by input. */
    public double[] toScreenCoordinates(double logicalX, double logicalY) {
        double offsetX = viewportWidth * 0.5 * (1.0 - uiScale);
        double offsetY = viewportHeight * 0.5 * (1.0 - uiScale);
        return new double[] {offsetX + logicalX * uiScale, offsetY + logicalY * uiScale};
    }

    private void tick0() {
        root.tick();
    }

    private boolean mouseClicked0(double mouseX, double mouseY, int button, Font font) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        double offsetX = viewportWidth * 0.5 * (1.0 - uiScale);
        double offsetY = viewportHeight * 0.5 * (1.0 - uiScale);
        mouseX = (mouseX - offsetX) / uiScale;
        mouseY = (mouseY - offsetY) / uiScale;

        VantaUiNode popupTarget = root.dropdownPopupAt(
                mouseX, mouseY, logicalViewportWidth(), logicalViewportHeight());
        if (popupTarget != null) {
            setFocused(popupTarget);
            int option = popupTarget.dropdownOptionAt(
                    mouseY, logicalViewportWidth(), logicalViewportHeight());
            popupTarget.selectDropdownOption(option);
            lastWidth = -1;
            invalidateRender();
            return true;
        }

        VantaUiNode scrollTarget = root.beginScrollbarDrag(mouseX, mouseY);
        if (scrollTarget != null) {
            if (root.closeDropdownsExcept(null)) lastWidth = -1;
            setFocused(null);
            interactions.captureScrollbar(scrollTarget);
            invalidateRender();
            return true;
        }

        VantaUiNode target = root.hitTest(mouseX, mouseY);
        boolean dropdownClosed = root.closeDropdownsExcept(target);
        setFocused(target);
        if (target == null) {
            if (dropdownClosed) {
                lastWidth = -1;
                invalidateRender();
            }
            return dropdownClosed;
        }
        target.click(mouseX, mouseY, button, font);
        invalidateRender();
        if (target.kind() == VantaUiNode.Kind.SLIDER) interactions.captureSlider(target);

        int layoutWidth = lastWidth;
        int layoutHeight = lastHeight;
        lastWidth = -1;
        if (target.isDropdownOpen() && layoutWidth > 0 && layoutHeight > 0) {
            layout(font, layoutWidth, layoutHeight);
            root.revealDescendant(target, target.height());
            lastWidth = -1;
            layout(font, layoutWidth, layoutHeight);
        }
        return true;
    }

    private boolean mouseDragged0(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        double offsetX = viewportWidth * 0.5 * (1.0 - uiScale);
        double offsetY = viewportHeight * 0.5 * (1.0 - uiScale);
        if (!interactions.dragPointer(mouseX, mouseY, offsetX, offsetY, uiScale)) return false;
        lastWidth = -1;
        invalidateRender();
        return true;
    }

    private boolean mouseReleased0(int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        boolean handled = interactions.releasePointer(button);
        if (handled) invalidateRender();
        return handled;
    }

    private boolean mouseScrolled0(double mouseX, double mouseY, double amount) {
        double offsetX = viewportWidth * 0.5 * (1.0 - uiScale);
        double offsetY = viewportHeight * 0.5 * (1.0 - uiScale);
        double logicalMouseX = (mouseX - offsetX) / uiScale;
        double logicalMouseY = (mouseY - offsetY) / uiScale;
        if (root.scrollDropdownAt(logicalMouseX, logicalMouseY, amount,
                logicalViewportWidth(), logicalViewportHeight())) {
            invalidateRender();
            return true;
        }
        boolean popupClosed = root.closeDropdownsExcept(null);
        boolean handled = root.scrollAt(logicalMouseX, logicalMouseY, amount);
        if (handled || popupClosed) {
            lastWidth = -1;
            invalidateRender();
        }
        return handled || popupClosed;
    }

    private boolean keyPressed0(int keyCode, boolean shiftDown) {
        if (keyCode == 258) {
            if (root.closeDropdownsExcept(null)) lastWidth = -1;
            cycleFocus(shiftDown ? -1 : 1);
            invalidateRender();
            return true;
        }
        VantaUiNode focused = interactions.focused();
        if (focused == null) return false;
        if (keyCode == 256 && focused.closeDropdown()) {
            lastWidth = -1;
            invalidateRender();
            return true;
        }
        if (keyCode == InputConstants.KEY_V && Minecraft.getInstance().hasControlDown()
                && focused.paste(Minecraft.getInstance().keyboardHandler.getClipboard())) {
            invalidateRender();
            return true;
        }
        if (focused.editKey(keyCode)) {
            invalidateRender();
            return true;
        }

        switch (keyCode) {
            case 257, 32 -> focused.activate();
            case 263, 265 -> focused.adjust(-1);
            case 262, 264 -> focused.adjust(1);
            default -> { return false; }
        }
        invalidateRender();
        if (focused.kind() == VantaUiNode.Kind.DROPDOWN) {
            lastWidth = -1;
            if (focused.isDropdownOpen()) pendingFocusReveal = focused;
        }
        return true;
    }

    private boolean charTyped0(int codepoint) {
        VantaUiNode focused = interactions.focused();
        boolean handled = focused != null && focused.charTyped(codepoint);
        if (handled) invalidateRender();
        return handled;
    }

    public void dispose() {
        interactions.clear();
        for (AutoCloseable subscription : stateSubscriptions) {
            try {
                subscription.close();
            } catch (Exception ignored) {
                // A failed listener removal must not prevent the rest of screen teardown.
            }
        }
        stateSubscriptions.clear();
        hovered = null;
        pendingFocusReveal = null;
        lastHitTestX = Integer.MIN_VALUE;
        lastHitTestY = Integer.MIN_VALUE;
        root.closeDropdownsExcept(null);
        root.clearHover();
        lastFrameNanos = 0L;
        lastUiRenderNanos = 0L;
        averageUiRenderNanos = 0L;
    }

    /** Moves keyboard focus to {@code node}; used to keep a search field focused across rebuilds. */
    public void focus(VantaUiNode node) {
        setFocused(node);
    }

    private void setFocused(VantaUiNode node) {
        pendingFocusReveal = null;
        interactions.focus(node);
        invalidateRender();
    }

    private void cycleFocus(int direction) {
        VantaUiNode next = interactions.cycleFocus(direction);
        pendingFocusReveal = next;
    }

    private void clearFocusIfDetached() {
        if (interactions.validateFocus()) pendingFocusReveal = null;
    }

    private void renderTooltip(GuiGraphicsExtractor graphics, Font font, int screenWidth, int screenHeight) {
        if (hovered == null || hovered.tooltip().isBlank()) return;
        List<String> lines = wrapTooltip(font, hovered.tooltip(), Math.max(80, Math.min(260, screenWidth - 36)));
        int textWidth = 0;
        for (String line : lines) textWidth = Math.max(textWidth, VantaUiNode.textWidth(font, line, VantaUiNode.UI_FONT));
        int boxWidth = textWidth + 20;
        int boxHeight = 14 + lines.size() * TOOLTIP_LINE;
        int tooltipX = Math.max(6, Math.min(screenWidth - boxWidth - 6,
                hovered.x() + (hovered.width() - boxWidth) / 2));
        int tooltipY = hovered.y() - boxHeight - 7;
        if (tooltipY < 6) tooltipY = Math.min(screenHeight - boxHeight - 6, hovered.y() + hovered.height() + 7);

        name.vantaclient.client.gui.nvg.Vg.glow(graphics, tooltipX, tooltipY, boxWidth, boxHeight, 9, 12, 0x66000000);
        VantaUiTheme.fillSquircle(graphics, tooltipX, tooltipY, boxWidth, boxHeight, 9, VantaUiTheme.TOOLTIP_SURFACE);
        VantaUiTheme.outlineSquircle(graphics, tooltipX, tooltipY, boxWidth, boxHeight, 9,
                VantaUiTheme.withAlpha(theme.accent(), 150));
        for (int i = 0; i < lines.size(); i++) {
            int lineY = tooltipY + 8 + i * TOOLTIP_LINE;
            if (name.vantaclient.client.gui.nvg.Vg.surface()) {
                name.vantaclient.client.gui.nvg.Vg.text(graphics, VantaUiNode.UI_FONT, false, lines.get(i),
                        tooltipX + 10, lineY, VantaUiTheme.TEXT_PRIMARY);
            } else {
                graphics.text(font, VantaUiNode.styledText(lines.get(i), VantaUiNode.UI_FONT),
                        tooltipX + 10, lineY, VantaUiTheme.TEXT_PRIMARY, false);
            }
        }
    }

    private static final int TOOLTIP_LINE = 13;
    private static final int TOOLTIP_MAX_LINES = 4;

    /** Greedy word wrap; anything past the last line is cut with the usual ellipsis. */
    private static List<String> wrapTooltip(Font font, String text, int maxWidth) {
        List<String> lines = new ArrayList<>();
        String line = "";
        String[] words = text.trim().split("\\s+");
        for (int i = 0; i < words.length; i++) {
            String next = line.isEmpty() ? words[i] : line + " " + words[i];
            if (line.isEmpty() || VantaUiNode.textWidth(font, next, VantaUiNode.UI_FONT) <= maxWidth) {
                line = next;
                continue;
            }
            if (lines.size() == TOOLTIP_MAX_LINES - 1) {
                line = line + " " + String.join(" ", java.util.Arrays.copyOfRange(words, i, words.length));
                break;
            }
            lines.add(line);
            line = words[i];
        }
        lines.add(VantaUiNode.fitText(font, line, maxWidth, VantaUiNode.UI_FONT));
        return lines;
    }
}
