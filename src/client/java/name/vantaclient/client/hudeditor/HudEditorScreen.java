package name.vantaclient.client.hudeditor;

import com.mojang.blaze3d.platform.InputConstants;
import name.vantaclient.client.gui.VantaText;
import name.vantaclient.client.gui.compose.VantaCompose;
import name.vantaclient.client.gui.compose.components.VantaComponents;
import net.minecraft.client.Minecraft;
import name.vantaclient.client.gui.menu.MenuComponents;
import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.gui.menu.ModSettingsPage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.feature.HudEditorFeature;
import name.vantaclient.client.hud.VanillaHudElement;
import name.vantaclient.client.hud.HudBackgroundRenderer;
import name.vantaclient.client.gui.framework.VantaUiNode;
import name.vantaclient.client.gui.framework.VantaUiMotion;
import name.vantaclient.client.gui.framework.VantaUiRuntime;
import name.vantaclient.client.gui.framework.VantaUiTheme;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

public class HudEditorScreen extends Screen implements VantaCompose.Screen {
    private float entrance = 0.0f;
    private float selectionPulse = 0.0f;
    private long lastAnimationFrameNanos;
    private boolean panelPointer;
    private boolean toolbarPointer;
    private boolean libraryPointer;
    private boolean shiftHeld;
    private boolean marquee;
    private int marqueeX0, marqueeY0, marqueeX1, marqueeY1;
    private boolean marqueeAdditive;
    private HudElement collapseTo;
    private final HudLibraryPanel library = new HudLibraryPanel();
    private VantaUiRuntime toolbarRuntime;
    private final net.minecraft.client.gui.screens.Screen parent;

    public HudEditorScreen(net.minecraft.client.gui.screens.Screen parent) {
        super(Component.literal("HUD Editor"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        HudEditorFeature.INSTANCE.setEnabled(true);
        HudManager.refreshVisibleElements();
        buildToolbar();
    }

    private void buildToolbar() {
        if (toolbarRuntime != null) toolbarRuntime.dispose();
        // GUI scale 3 commonly yields a 640×360 viewport and scale 4
        // roughly 480×270; compact the toolbar by either dimension.
        boolean compact = VantaUiRuntime.designWidth(width, height) < 700.0f
                || VantaUiRuntime.designHeight(width, height) < 400.0f;
        boolean showGridControl = !compact;
        int toolbarHeight = compact ? 52 : 64;
        var menuFont = font;

        VantaUiNode root = VantaUiNode.row(0, 0).height(toolbarHeight)
                .align(VantaUiNode.Alignment.START);
        VantaUiNode toolbar = VantaUiNode.row(compact ? 10 : 14, compact ? 14 : 20)
                .height(toolbarHeight).flex(1)
                .background(VantaUiTheme.surface(0xFA101113)).border(VantaUiTheme.surface(0x2EFFFFFF)).radius(compact ? 14 : 18)
                .align(VantaUiNode.Alignment.CENTER);
        toolbar.add(VantaUiNode.image(Identifier.fromNamespaceAndPath(
                "vanta", "textures/gui/title/mark_small.png"))
                .size(compact ? 22 : 28, compact ? 22 : 28));
        toolbar.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            MenuTheme.text(g, f, "HUD editor", x, y + (compact ? h / 2 : h / 2 - 9),
                    MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
            if (!compact) {
                MenuTheme.text(g, f, "Shift-click to select several, Ctrl+Z to undo", x, y + h / 2 + 11,
                        MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
            }
        }).width(compact ? 96 : 250).height(40));
        toolbar.add(VantaUiNode.spacer(1).flex(1));
        toolbar.add(MenuComponents.button(menuFont, "Undo", null, false, HudEditState::undo)
                .size(compact ? 58 : 72, compact ? 34 : 40).tooltip("Undo the last change (Ctrl+Z)"));
        toolbar.add(MenuComponents.button(menuFont, "Redo", null, false, HudEditState::redo)
                .size(compact ? 58 : 72, compact ? 34 : 40).tooltip("Redo (Ctrl+Y)"));
        if (showGridControl) {
            toolbar.add(toolbarSwitch("Grid", () -> VantaClientPreferences.get().hudShowGrid, value -> {
                VantaClientPreferences.get().hudShowGrid = value;
                VantaClientPreferences.save();
            }));
        }
        toolbar.add(toolbarSwitch("Snap", () -> VantaClientPreferences.get().hudSnapToGrid, value -> {
            VantaClientPreferences.get().hudSnapToGrid = value;
            VantaClientPreferences.save();
        }));
        toolbar.add(MenuComponents.button(menuFont, "Done", null, true, this::onClose)
                .size(compact ? 72 : 96, compact ? 34 : 40).tooltip("Finish editing the HUD"));
        root.add(toolbar);
        toolbarRuntime = new VantaUiRuntime(root);
        toolbarRuntime.setScale((float) VantaClientPreferences.get().uiScale);
        toolbarRuntime.layout(font, width, height);
    }

    private static VantaUiNode toolbarSwitch(String label, java.util.function.BooleanSupplier value,
                                             java.util.function.Consumer<Boolean> setter) {
        VantaUiNode group = VantaUiNode.row(10, 0).height(40).align(VantaUiNode.Alignment.CENTER);
        group.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> MenuTheme.text(g, f, label, x, y + h / 2,
                MenuTheme.textDim(), MenuTheme.FONT_MEDIUM)).width(MenuTheme.width(
                Minecraft.getInstance().font, label, MenuTheme.FONT_MEDIUM) + 2).height(32));
        group.add(ModSettingsPage.toggleControl(value, setter).width(70).height(32));
        return group;
    }

    /** Minimizes or restores the HUD library; used by the screenshot tests. */
    public void setLibraryCollapsed(boolean collapsed) {
        library.setCollapsedForTest(collapsed);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float delta = graphics.partialTicks();
        renderEditor(graphics, mouseX, mouseY, delta);
    }

    private void renderEditor(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        Minecraft mc = Minecraft.getInstance();
        VantaClientPreferences preferences = VantaClientPreferences.get();
        boolean animations = preferences.animations;
        long nowNanos = System.nanoTime();
        float animationDeltaSeconds = VantaUiMotion.frameDeltaSeconds(
                lastAnimationFrameNanos, nowNanos);
        lastAnimationFrameNanos = nowNanos;
        entrance = VantaUiMotion.approach(
                entrance, 1.0f, 12.0f, animationDeltaSeconds, animations);

        VantaCompose.renderScrim(graphics, width, height);
        if (preferences.hudShowGrid) drawGrid(graphics, preferences.hudGridSize, entrance);

        HudMouseHandler.updateHover(mouseX, mouseY);
        HudBackgroundRenderer.render(graphics);
        HudManager.render(graphics);
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            renderChrome(graphics, mc, preferences, mouseX, mouseY, animations, animationDeltaSeconds);
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
        super.extractRenderState(graphics);
    }

    private void renderChrome(GuiGraphicsExtractor graphics, Minecraft mc, VantaClientPreferences preferences,
                              int mouseX, int mouseY, boolean animations, float animationDeltaSeconds) {
        HudEditState.syncFromPanel();
        drawElementHitboxes(graphics, preferences.accent.color());

        java.util.List<HudElement> selection = HudEditState.selection();
        HudElement focused = selection.size() == 1 ? selection.get(0) : HudMouseHandler.getHovered();
        selectionPulse = VantaUiMotion.approach(selectionPulse,
                focused == null && selection.isEmpty() ? 0.0f : 1.0f, 15.0f, animationDeltaSeconds, animations);
        int accent = preferences.accent.color();
        if (selection.size() > 1) {
            for (HudElement element : selection) drawSelection(graphics, element, accent, selectionPulse);
            int[] box = selectionBounds(selection);
            drawRoundedOutline(graphics, box[0] - 6, box[1] - 6, box[2] + 12, box[3] + 12, 10, accent, 1);
            drawTag(graphics, selection.size() + " selected", box[0] - 6, box[1] - 6, accent);
        } else if (focused != null) {
            drawSelection(graphics, focused, accent, selectionPulse);
            drawTag(graphics, elementName(focused) + "   x " + focused.getHitboxX() + "  y " + focused.getHitboxY()
                    + "  " + focused.getHitboxWidth() + "×" + focused.getHitboxHeight()
                    + "  " + Math.round(focused.getScale() * 100) + "%", focused.getHitboxX() - 3,
                    focused.getHitboxY() - 3, accent);
            if (selection.size() == 1) drawHandles(graphics, focused, accent);
        }
        drawGuides(graphics);
        if (marquee) {
            int x1 = Math.min(marqueeX0, marqueeX1), y1 = Math.min(marqueeY0, marqueeY1);
            int x2 = Math.max(marqueeX0, marqueeX1), y2 = Math.max(marqueeY0, marqueeY1);
            graphics.fill(x1, y1, x2, y2, VantaUiTheme.withAlpha(accent, 0x22));
            drawRoundedOutline(graphics, x1, y1, Math.max(1, x2 - x1), Math.max(1, y2 - y1), 2, accent, 1);
        }

        if (toolbarRuntime != null) {
            toolbarRuntime.setScale((float) preferences.uiScale);
            toolbarRuntime.render(graphics, font, width, height, mouseX, mouseY);
        }
        library.render(graphics, width, height, mouseX, mouseY, animationDeltaSeconds, animations,
                preferences.accent.color());
        HudSettingsPanel.render(graphics, mouseX, mouseY);
        drawArrangeBar(graphics, mouseX, mouseY, accent);
        drawInteractionHint(graphics, mc);
        library.renderGhost(graphics, mouseX, mouseY, animationDeltaSeconds, animations,
                preferences.accent.color());
    }

    /** Gui units covering {@code devicePixels} on screen, so overlay chrome keeps one physical size. */
    private float dev(float devicePixels) {
        float gui = (float) Minecraft.getInstance().getWindow().getGuiScale();
        return devicePixels / Math.max(1.0f, gui);
    }

    private int devInt(float devicePixels) {
        return Math.max(1, Math.round(dev(devicePixels)));
    }

    /** Right edge of the free canvas: the inspector takes the right side while it is open. */
    private int rightLimit() {
        return HudSettingsPanel.isOpen() ? Math.max(devInt(400), width - HudSettingsPanel.guiWidth() - devInt(12)) : width;
    }

    private void drawInteractionHint(GuiGraphicsExtractor graphics, Minecraft mc) {
        String[] hints = !HudEditState.selection().isEmpty()
                ? new String[]{"Arrows nudge", "Drag corners to resize", "Alt turns snapping off", "Del removes", "Esc to deselect"}
                : new String[]{"Drag from the library to add", "Drag to move", "Shift-click selects several", "Esc to exit"};
        float size = dev(13.0f);
        int gap = devInt(28);
        int pad = devInt(24);
        // Drop the leading hints until the pill fits the screen so it never runs off the edges.
        int total = hintsWidth(hints, size, gap);
        while (hints.length > 1 && total + pad * 2 > rightLimit() - library.bottomClearance(height) - devInt(32)) {
            hints = java.util.Arrays.copyOfRange(hints, 1, hints.length);
            total = hintsWidth(hints, size, gap);
        }
        int w = total + pad * 2;
        int h = devInt(36);
        int left = library.bottomClearance(height);
        int x = left + (rightLimit() - left - w) / 2;
        int y = this.height - h - devInt(20);
        fillRounded(graphics, x, y, w, h, h / 2, VantaUiTheme.surface(0xDB101113));
        drawRoundedOutline(graphics, x, y, w, h, h / 2, VantaUiTheme.surface(0x2EFFFFFF), 1);
        int tx = x + pad;
        for (int i = 0; i < hints.length; i++) {
            VantaText.draw(graphics, hints[i], tx, y + h / 2.0f, size, VantaUiTheme.surface(0xFFCFCDC7), VantaText.Weight.MEDIUM);
            tx += VantaText.width(hints[i], size, VantaText.Weight.MEDIUM);
            if (i < hints.length - 1) {
                name.vantaclient.client.gui.nvg.Vg.fill(graphics, tx + gap / 2, y + h / 4, tx + gap / 2 + 1, y + h - h / 4, VantaUiTheme.surface(0x33FFFFFF));
                tx += gap;
            }
        }
    }

    private static int hintsWidth(String[] hints, float size, int gap) {
        int total = 0;
        for (String hint : hints) total += VantaText.width(hint, size, VantaText.Weight.MEDIUM);
        return total + gap * (hints.length - 1);
    }

    private void drawGrid(GuiGraphicsExtractor graphics, int spacing, float opacity) {
        int color = VantaUiTheme.withAlpha(VantaClientPreferences.get().accent.color(),
                Math.round(34.0f * opacity));
        for (int y = 12; y < height; y += spacing) {
            for (int x = 12; x < width; x += spacing) {
                graphics.fill(x, y, x + 1, y + 1, color);
            }
        }
    }

    private static String elementName(HudElement element) {
        return element.getDisplayName();
    }

    private void drawElementHitboxes(GuiGraphicsExtractor graphics, int accent) {
        HudElement hovered = HudMouseHandler.getHovered();
        for (HudElement element : HudManager.getElements()) {
            if (!element.isPlaced()) continue;
            // Draw the guide on the exact hit-test/background rectangle. Selection
            // emphasis is a separate outer outline and must not redefine the hitbox.
            int x = element.getHitboxX();
            int y = element.getHitboxY();
            int w = Math.max(1, element.getHitboxWidth());
            int h = Math.max(1, element.getHitboxHeight());
            boolean selected = HudEditState.isSelected(element);
            boolean hot = selected || element == hovered;
            fillRounded(graphics, x, y, w, h, 6,
                    hot ? VantaUiTheme.withAlpha(accent, 0x2E) : VantaUiTheme.surface(0x12FFFFFF));
            drawRoundedOutline(graphics, x, y, w, h, 6,
                    hot ? accent : VantaUiTheme.surface(0x3DFFFFFF), 1);
        }
    }

    private void drawSelection(GuiGraphicsExtractor graphics, HudElement element,
                               int accent, float pulse) {
        int x = element.getHitboxX() - 3;
        int y = element.getHitboxY() - 3;
        int w = Math.max(12, element.getHitboxWidth() + 6);
        int h = Math.max(12, element.getHitboxHeight() + 6);
        int color = (Math.round(120.0f + 100.0f * pulse) << 24)
                | (accent & VantaUiTheme.surface(0x00FFFFFF));
        drawRoundedOutline(graphics, x, y, w, h, 8, color, 1);
    }

    private void drawTag(GuiGraphicsExtractor graphics, String label, int anchorX, int anchorY, int accent) {
        float size = dev(12.0f);
        int tagHeight = devInt(26);
        int tagWidth = VantaText.width(label, size, VantaText.Weight.BOLD) + devInt(24);
        int x = Math.max(8, Math.min(anchorX, width - tagWidth - 8));
        int toolbarBottom = devInt(96);
        int y = anchorY - tagHeight - devInt(10);
        if (y < toolbarBottom) y = Math.min(height - tagHeight - 4, anchorY + devInt(10));
        fillRounded(graphics, x, y, tagWidth, tagHeight, tagHeight / 2, accent);
        VantaText.drawCentered(graphics, label, x + tagWidth / 2.0f, y + tagHeight / 2.0f, size,
                VantaUiTheme.surface(0xFFFFFFFF), VantaText.Weight.BOLD);
    }

    private static int[] selectionBounds(java.util.List<HudElement> elements) {
        int x1 = Integer.MAX_VALUE, y1 = Integer.MAX_VALUE, x2 = Integer.MIN_VALUE, y2 = Integer.MIN_VALUE;
        for (HudElement e : elements) {
            x1 = Math.min(x1, e.getHitboxX());
            y1 = Math.min(y1, e.getHitboxY());
            x2 = Math.max(x2, e.getHitboxX() + e.getHitboxWidth());
            y2 = Math.max(y2, e.getHitboxY() + e.getHitboxHeight());
        }
        return new int[]{x1, y1, x2 - x1, y2 - y1};
    }

    private void drawHandles(GuiGraphicsExtractor graphics, HudElement e, int accent) {
        int size = devInt(8);
        int x = e.getHitboxX(), y = e.getHitboxY(), w = e.getHitboxWidth(), h = e.getHitboxHeight();
        int[][] corners = {{x, y}, {x + w, y}, {x, y + h}, {x + w, y + h}};
        for (int[] c : corners) {
            fillRounded(graphics, c[0] - size / 2, c[1] - size / 2, size, size, Math.max(1, size / 4),
                    VantaUiTheme.surface(0xFFFFFFFF));
            drawRoundedOutline(graphics, c[0] - size / 2, c[1] - size / 2, size, size, Math.max(1, size / 4), accent, 1);
        }
    }

    private void drawGuides(GuiGraphicsExtractor graphics) {
        int color = VantaUiTheme.surface(0xFFFF5FA2);
        for (int x : HudMouseHandler.guidesX()) graphics.fill(x, 0, x + 1, height, color);
        for (int y : HudMouseHandler.guidesY()) graphics.fill(0, y, width, y + 1, color);
    }

    // ------------------------------------------------------------------ arrange bar

    private record BarItem(String label, Runnable action, boolean enabled, boolean danger) {}

    private java.util.List<BarItem> barItems() {
        int count = HudEditState.selection().size();
        boolean spread = count >= 3;
        return java.util.List.of(
                new BarItem("Left", () -> HudEditState.align(HudEditState.Align.LEFT), true, false),
                new BarItem("Center", () -> HudEditState.align(HudEditState.Align.CENTER), true, false),
                new BarItem("Right", () -> HudEditState.align(HudEditState.Align.RIGHT), true, false),
                new BarItem("Top", () -> HudEditState.align(HudEditState.Align.TOP), true, false),
                new BarItem("Middle", () -> HudEditState.align(HudEditState.Align.MIDDLE), true, false),
                new BarItem("Bottom", () -> HudEditState.align(HudEditState.Align.BOTTOM), true, false),
                new BarItem("Spread H", () -> HudEditState.distribute(true), spread, false),
                new BarItem("Spread V", () -> HudEditState.distribute(false), spread, false),
                new BarItem("Delete", HudEditState::deleteSelection, true, true));
    }

    /** Pill geometry: x, y, w, h, followed by one x/width pair per item. */
    private int[] barLayout(java.util.List<BarItem> items) {
        float size = dev(12.0f);
        int padX = devInt(12), gap = devInt(2);
        int total = devInt(8);
        int[] widths = new int[items.size()];
        for (int i = 0; i < items.size(); i++) {
            widths[i] = VantaText.width(items.get(i).label(), size, VantaText.Weight.MEDIUM) + padX * 2;
            total += widths[i] + gap;
        }
        int h = devInt(34);
        int left = library.bottomClearance(height);
        int x = Math.max(devInt(8), left + (rightLimit() - left - total) / 2);
        int y = height - devInt(20) - devInt(36) - devInt(10) - h;
        int[] out = new int[4 + items.size() * 2];
        out[0] = x; out[1] = y; out[2] = total; out[3] = h;
        int cursor = x + devInt(4);
        for (int i = 0; i < items.size(); i++) {
            out[4 + i * 2] = cursor;
            out[5 + i * 2] = widths[i];
            cursor += widths[i] + gap;
        }
        return out;
    }

    private void drawArrangeBar(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int accent) {
        if (HudEditState.selection().isEmpty()) return;
        java.util.List<BarItem> items = barItems();
        int[] l = barLayout(items);
        fillRounded(graphics, l[0], l[1], l[2], l[3], l[3] / 2, VantaUiTheme.surface(0xE6101113));
        drawRoundedOutline(graphics, l[0], l[1], l[2], l[3], l[3] / 2, VantaUiTheme.surface(0x2EFFFFFF), 1);
        float size = dev(12.0f);
        for (int i = 0; i < items.size(); i++) {
            BarItem item = items.get(i);
            int bx = l[4 + i * 2], bw = l[5 + i * 2];
            int by = l[1] + devInt(4), bh = l[3] - devInt(8);
            boolean hot = item.enabled() && mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + bh;
            if (hot) fillRounded(graphics, bx, by, bw, bh, bh / 2,
                    item.danger() ? VantaUiTheme.surface(0x55EF5D6B) : VantaUiTheme.withAlpha(accent, 0x55));
            int color = !item.enabled() ? VantaUiTheme.surface(0xFF606163)
                    : item.danger() ? VantaUiTheme.surface(0xFFEF8A94) : VantaUiTheme.surface(0xFFDDDBD5);
            VantaText.drawCentered(graphics, item.label(), bx + bw / 2.0f, by + bh / 2.0f, size, color,
                    VantaText.Weight.MEDIUM);
        }
    }

    private boolean arrangeBarClicked(double mouseX, double mouseY) {
        if (HudEditState.selection().isEmpty()) return false;
        java.util.List<BarItem> items = barItems();
        int[] l = barLayout(items);
        if (mouseX < l[0] || mouseX > l[0] + l[2] || mouseY < l[1] || mouseY > l[1] + l[3]) return false;
        for (int i = 0; i < items.size(); i++) {
            int bx = l[4 + i * 2], bw = l[5 + i * 2];
            if (mouseX >= bx && mouseX < bx + bw && items.get(i).enabled()) items.get(i).action().run();
        }
        return true;
    }

    private static void drawRoundedOutline(GuiGraphicsExtractor graphics, int x, int y,
                                            int width, int height, int radius,
                                            int color, int thickness) {
        VantaUiTheme.outlineSquircle(graphics, x, y, width, height, radius, color, thickness);
    }

    private static void fillRounded(GuiGraphicsExtractor graphics, int x, int y,
                                     int width, int height, int radius, int color) {
        VantaUiTheme.fillSquircle(graphics, x, y, width, height, radius, color);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event,
                                boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (HudSettingsPanel.mouseClicked(mouseX, mouseY, event.button())) {
            panelPointer = true;
            return true;
        }
        if (library.mouseClicked(mouseX, mouseY, event.button())) {
            libraryPointer = event.button() == InputConstants.MOUSE_BUTTON_LEFT;
            return true;
        }
        if (toolbarRuntime != null
                && toolbarRuntime.mouseClicked(mouseX, mouseY, event.button(), font)) {
            toolbarPointer = true;
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (arrangeBarClicked(mouseX, mouseY)) return true;
            boolean additive = shiftHeld;
            java.util.List<HudElement> selection = HudEditState.selection();
            if (selection.size() == 1) {
                int handle = HudMouseHandler.handleAt(selection.get(0), mouseX, mouseY, devInt(7));
                if (handle >= 0) {
                    HudMouseHandler.startResize(selection.get(0), handle);
                    return true;
                }
            }
            HudMouseHandler.updateHover(mouseX, mouseY);
            HudElement hovered = HudMouseHandler.getHovered();
            collapseTo = null;
            if (hovered != null) {
                if (additive) {
                    HudEditState.select(hovered, true);
                    return true;
                }
                if (!HudEditState.isSelected(hovered)) HudEditState.select(hovered, false);
                else if (selection.size() > 1) collapseTo = hovered;
                HudMouseHandler.startDragging(hovered, mouseX, mouseY);
                return true;
            }
            marquee = true;
            marqueeAdditive = additive;
            marqueeX0 = marqueeX1 = (int) mouseX;
            marqueeY0 = marqueeY1 = (int) mouseY;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            boolean moved = HudMouseHandler.hasMoved();
            boolean placedFromLibrary = library.placedByDrag();
            boolean consumedByPanel = panelPointer || toolbarPointer || libraryPointer || placedFromLibrary;
            boolean libraryHandled = library.mouseReleased(event.x(), event.y(), width, height);
            consumedByPanel |= libraryHandled;
            HudMouseHandler.release();
            libraryPointer = false;
            HudSettingsPanel.mouseReleased();
            panelPointer = false;
            toolbarPointer = false;
            if (marquee) {
                marquee = false;
                int x1 = Math.min(marqueeX0, marqueeX1), y1 = Math.min(marqueeY0, marqueeY1);
                int x2 = Math.max(marqueeX0, marqueeX1), y2 = Math.max(marqueeY0, marqueeY1);
                java.util.List<HudElement> hit = new java.util.ArrayList<>();
                if (x2 - x1 > 3 || y2 - y1 > 3) {
                    for (HudElement element : HudManager.getElements()) {
                        if (!element.isPlaced()) continue;
                        if (element.getHitboxX() < x2 && element.getHitboxX() + element.getHitboxWidth() > x1
                                && element.getHitboxY() < y2 && element.getHitboxY() + element.getHitboxHeight() > y1) {
                            hit.add(element);
                        }
                    }
                    HudEditState.setSelection(hit, marqueeAdditive);
                } else if (!marqueeAdditive) {
                    HudEditState.clearSelection();
                }
            } else if (!moved && !consumedByPanel && collapseTo != null) {
                HudEditState.select(collapseTo, false);
            }
            collapseTo = null;
        }
        if (toolbarRuntime != null) toolbarRuntime.mouseReleased(event.button());
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event,
                                double dragX, double dragY) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (panelPointer) {
            HudSettingsPanel.mouseDragged(mouseX, mouseY);
            return true;
        }
        if (toolbarPointer) return true;
        if (libraryPointer) {
            library.mouseDragged(mouseX, mouseY);
            if (library.placedByDrag()) libraryPointer = false;
            return true;
        }
        if (marquee) {
            marqueeX1 = (int) mouseX;
            marqueeY1 = (int) mouseY;
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            HudMouseHandler.drag(mouseX, mouseY);
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (HudSettingsPanel.mouseScrolled(mouseX, mouseY, scrollY)) return true;
        if (library.mouseScrolled(mouseX, mouseY, scrollY)) return true;
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        boolean shiftDown = (event.modifiers() & 1) != 0;
        if (library.keyPressed(event.key())) return true;
        if (HudSettingsPanel.keyPressed(event.key(), shiftDown)) return true;
        if (toolbarRuntime != null && toolbarRuntime.keyPressed(event.key(), shiftDown)) return true;
        int key = event.key();
        if (key == InputConstants.KEY_LSHIFT || key == InputConstants.KEY_RSHIFT) {
            shiftHeld = true;
        }
        if (key == InputConstants.KEY_LALT || key == InputConstants.KEY_RALT) {
            HudMouseHandler.setAltDown(true);
        }
        boolean ctrl = (event.modifiers() & 10) != 0;
        if (ctrl && key == InputConstants.KEY_Z) {
            if (shiftDown) HudEditState.redo(); else HudEditState.undo();
            return true;
        }
        if (ctrl && key == InputConstants.KEY_Y) {
            HudEditState.redo();
            return true;
        }
        if (ctrl && key == InputConstants.KEY_A) {
            HudEditState.selectAll();
            return true;
        }
        if (!HudEditState.selection().isEmpty()) {
            int step = shiftDown ? 8 : 1;
            switch (key) {
                case InputConstants.KEY_LEFT -> { HudEditState.nudge(-step, 0); return true; }
                case InputConstants.KEY_RIGHT -> { HudEditState.nudge(step, 0); return true; }
                case InputConstants.KEY_UP -> { HudEditState.nudge(0, -step); return true; }
                case InputConstants.KEY_DOWN -> { HudEditState.nudge(0, step); return true; }
                case InputConstants.KEY_DELETE, InputConstants.KEY_BACKSPACE -> {
                    HudEditState.deleteSelection();
                    return true;
                }
                case InputConstants.KEY_ESCAPE -> {
                    HudEditState.clearSelection();
                    return true;
                }
                default -> { }
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (event.key() == InputConstants.KEY_LSHIFT
                || event.key() == InputConstants.KEY_RSHIFT) {
            shiftHeld = false;
        }
        if (event.key() == InputConstants.KEY_LALT
                || event.key() == InputConstants.KEY_RALT) {
            HudMouseHandler.setAltDown(false);
        }
        return super.keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (library.charTyped(event.codepoint())) return true;
        return super.charTyped(event);
    }

    @Override
    public void removed() {
        HudMouseHandler.release();
        HudMouseHandler.setAltDown(false);
        HudEditState.reset();
        panelPointer = false;
        toolbarPointer = false;
        if (toolbarRuntime != null) toolbarRuntime.dispose();
        library.clear();
        HudSettingsPanel.clear();
        HudEditorFeature.INSTANCE.setEnabled(false);
        HudManager.refreshVisibleElements();
        super.removed();
    }

    @Override
    public void onClose() {
        HudMouseHandler.release();
        panelPointer = false;
        libraryPointer = false;
        library.clear();
        HudSettingsPanel.clear();
        if (parent != null) Minecraft.getInstance().gui.setScreen(parent);
        else super.onClose();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }
}
