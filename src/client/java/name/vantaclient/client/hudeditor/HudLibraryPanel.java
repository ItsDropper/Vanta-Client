package name.vantaclient.client.hudeditor;

import com.mojang.blaze3d.platform.InputConstants;
import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.VantaText;
import name.vantaclient.client.gui.framework.VantaUiMotion;
import name.vantaclient.client.gui.framework.VantaUiTheme;
import name.vantaclient.client.gui.nvg.Vg;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The HUD library: every HUD Vanta knows about, built-in or registered through the API, as a
 * card with a live preview. Cards are dragged onto the screen to place them; nothing is drawn
 * on the screen until it has been placed from here.
 *
 * <p>All metrics are in physical pixels converted through {@link #dev}, so the panel keeps one
 * size on screen at every GUI scale.
 */
public final class HudLibraryPanel {
    private static final float DRAG_THRESHOLD = 4.0f;

    private final Map<HudElement, Float> hover = new IdentityHashMap<>();
    private final List<Entry> entries = new ArrayList<>();

    private boolean collapsed;
    private boolean positionLoaded;
    private int posX, posY;
    private boolean moving;
    private boolean movedByDrag;
    private double grabX, grabY;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int listTop;
    private int listBottom;
    private int contentHeight;

    private float scroll;
    private float scrollTarget;
    private String query = "";
    private boolean searchFocused;

    private HudElement pressed;
    private double pressX;
    private double pressY;

    private HudElement ghost;
    private float ghostX;
    private float ghostY;
    private float ghostScale;
    private boolean ghostPlaced;
    private float removeHint;
    private final List<Preview> previews = new ArrayList<>();

    /** A card preview to draw with GuiGraphicsExtractor once the vector layer is recorded. */
    private record Preview(HudElement element, int x, int y, int w, int h, int clipTop, int clipBottom) {}

    /** One laid-out row: either a category heading or up to two cards. */
    private record Entry(String heading, HudElement left, HudElement right, int y, int height) {}

    // ---- geometry ---------------------------------------------------------------------------

    private static float dev(float devicePixels) {
        float gui = (float) Minecraft.getInstance().getWindow().getGuiScale();
        return devicePixels / Math.max(1.0f, gui);
    }

    private static int devInt(float devicePixels) {
        return Math.max(1, Math.round(dev(devicePixels)));
    }

    private void layout(int screenWidth, int screenHeight) {
        name.vantaclient.client.config.VantaClientPreferences prefs =
                name.vantaclient.client.config.VantaClientPreferences.get();
        if (!positionLoaded) {
            positionLoaded = true;
            collapsed = prefs.hudLibraryCollapsed;
            posX = prefs.hudLibraryX >= 0 ? prefs.hudLibraryX : devInt(16);
            posY = prefs.hudLibraryY >= 0 ? prefs.hudLibraryY : devInt(96);
        }
        panelW = Math.min(devInt(312), Math.round(screenWidth * 0.40f));
        int baseH = Math.max(devInt(200), screenHeight - devInt(96) - devInt(72));
        panelH = Math.max(devInt(200), Math.min(baseH, screenHeight - posY - devInt(16)));
        int shownW = collapsed ? pillW() : panelW;
        int shownH = collapsed ? pillH() : panelH;
        posX = Math.max(0, Math.min(posX, Math.max(0, screenWidth - shownW)));
        posY = Math.max(0, Math.min(posY, Math.max(0, screenHeight - shownH)));
        panelX = posX;
        panelY = posY;
        listTop = panelY + devInt(104);
        listBottom = panelY + panelH - devInt(12);

        entries.clear();
        int cardH = devInt(104);
        int gap = devInt(10);
        int headingH = devInt(30);
        int y = 0;
        String lastCategory = null;
        List<HudElement> shown = visibleElements();
        for (int i = 0; i < shown.size(); ) {
            HudElement first = shown.get(i);
            String category = first.getCategory();
            if (!category.equals(lastCategory)) {
                entries.add(new Entry(category, null, null, y, headingH));
                y += headingH;
                lastCategory = category;
            }
            HudElement second = null;
            if (i + 1 < shown.size() && shown.get(i + 1).getCategory().equals(category)) {
                second = shown.get(i + 1);
            }
            entries.add(new Entry(null, first, second, y, cardH));
            y += cardH + gap;
            i += second == null ? 1 : 2;
        }
        contentHeight = y;
        float max = Math.max(0, contentHeight - (listBottom - listTop));
        scrollTarget = Math.max(0, Math.min(scrollTarget, max));
        scroll = Math.max(0, Math.min(scroll, max));
    }

    private List<HudElement> visibleElements() {
        String needle = query.trim().toLowerCase(Locale.ROOT);
        List<HudElement> result = new ArrayList<>();
        for (HudElement element : HudManager.getElements()) {
            if (!needle.isEmpty()
                    && !element.getDisplayName().toLowerCase(Locale.ROOT).contains(needle)
                    && !element.getCategory().toLowerCase(Locale.ROOT).contains(needle)) continue;
            result.add(element);
        }
        result.sort((a, b) -> {
            int byCategory = Integer.compare(rank(a.getCategory()), rank(b.getCategory()));
            return byCategory != 0 ? byCategory : a.getCategory().compareTo(b.getCategory());
        });
        return result;
    }

    /** Vanta's own HUDs first, then add-on HUDs, then Minecraft's layout parts. */
    private static int rank(String category) {
        if (category.equals("Vanta")) return 0;
        if (category.equals("Minecraft layout")) return 2;
        return 1;
    }

    private int cardX(boolean right) {
        int inner = panelW - devInt(32);
        int gap = devInt(10);
        int cardW = (inner - gap) / 2;
        return panelX + devInt(16) + (right ? cardW + gap : 0);
    }

    private int cardW() {
        return (panelW - devInt(32) - devInt(10)) / 2;
    }

    /** Right edge of the panel when it reaches the bottom of the screen, so bottom chrome can sit beside it. */
    public int bottomClearance(int screenHeight) {
        return !collapsed && panelY + panelH > screenHeight - devInt(130) ? panelX + panelW + devInt(12) : 0;
    }

    private int pillW() {
        return devInt(52) + VantaText.width("HUD library", dev(13), VantaText.Weight.BOLD);
    }

    private int pillH() {
        return devInt(38);
    }

    private boolean pillContains(double mouseX, double mouseY) {
        return collapsed && mouseX >= panelX && mouseX <= panelX + pillW()
                && mouseY >= panelY && mouseY <= panelY + pillH();
    }

    private int minimizeX() {
        return panelX + panelW - devInt(42);
    }

    private int minimizeY() {
        return panelY + devInt(14);
    }

    private boolean minimizeHit(double mouseX, double mouseY) {
        return mouseX >= minimizeX() && mouseX <= minimizeX() + devInt(28)
                && mouseY >= minimizeY() && mouseY <= minimizeY() + devInt(28);
    }

    private void setCollapsed(boolean value) {
        collapsed = value;
        searchFocused = false;
        pressed = null;
        savePosition();
    }

    void setCollapsedForTest(boolean value) {
        positionLoaded = true;
        collapsed = value;
        searchFocused = false;
    }

    private void savePosition() {
        name.vantaclient.client.config.VantaClientPreferences prefs =
                name.vantaclient.client.config.VantaClientPreferences.get();
        prefs.hudLibraryCollapsed = collapsed;
        prefs.hudLibraryX = posX;
        prefs.hudLibraryY = posY;
        name.vantaclient.client.config.VantaClientPreferences.save();
    }

    public boolean contains(double mouseX, double mouseY) {
        return !collapsed && mouseX >= panelX && mouseX <= panelX + panelW
                && mouseY >= panelY && mouseY <= panelY + panelH;
    }

    public boolean isDraggingFromLibrary() {
        return ghost != null;
    }

    // ---- rendering --------------------------------------------------------------------------

    public void render(GuiGraphicsExtractor graphics, int screenWidth, int screenHeight, int mouseX, int mouseY,
                       float deltaSeconds, boolean animations, int accent) {
        layout(screenWidth, screenHeight);
        if (collapsed) {
            drawPill(graphics, mouseX, mouseY, accent);
            return;
        }
        scroll = VantaUiMotion.approach(scroll, scrollTarget, 18.0f, deltaSeconds, animations);

        HudElement dragging = HudMouseHandler.getDragging();
        boolean removing = dragging != null && dragging.isPlaced() && contains(mouseX, mouseY);
        removeHint = VantaUiMotion.approach(removeHint, removing ? 1.0f : 0.0f, 16.0f,
                deltaSeconds, animations);

        previews.clear();
        boolean vector = Vg.surface();
        for (Entry entry : entries) {
            if (entry.heading != null) continue;
            int y = listTop + entry.y - Math.round(scroll);
            if (y + entry.height < listTop || y > listBottom) continue;
            collectPreview(graphics, entry.left, cardX(false), y, vector);
            if (entry.right != null) collectPreview(graphics, entry.right, cardX(true), y, vector);
        }

        VantaUiTheme.fillSquircle(graphics, panelX, panelY, panelW, panelH, devInt(18), VantaUiTheme.surface(0xFA101113));
        VantaUiTheme.outlineSquircle(graphics, panelX, panelY, panelW, panelH, devInt(18),
                removeHint > 0.01f ? VantaText.mix(VantaUiTheme.surface(0x2EFFFFFF), VantaUiTheme.surface(0xFFE5646E), removeHint) : VantaUiTheme.surface(0x2EFFFFFF), 1);

        drawHeader(graphics, accent);
        drawSearch(graphics, accent);

        Vg.scissor(graphics, panelX + 1, listTop, panelX + panelW - 1, listBottom);
        try {
            if (entries.isEmpty()) {
                VantaText.drawCentered(graphics, "No HUDs match your search", panelX + panelW / 2.0f,
                        listTop + devInt(40), dev(12.5f), VantaUiTheme.surface(0xFF6F7581), VantaText.Weight.MEDIUM);
            }
            for (Entry entry : entries) {
                int y = listTop + entry.y - Math.round(scroll);
                if (y + entry.height < listTop || y > listBottom) continue;
                if (entry.heading != null) {
                    VantaText.draw(graphics, entry.heading, panelX + devInt(18), y + entry.height / 2.0f + dev(2),
                            dev(12), VantaUiTheme.surface(0xFFACAAA4), VantaText.Weight.BOLD);
                    continue;
                }
                drawCard(graphics, entry.left, cardX(false), y, mouseX, mouseY, deltaSeconds,
                        animations, accent);
                if (entry.right != null) {
                    drawCard(graphics, entry.right, cardX(true), y, mouseX, mouseY, deltaSeconds,
                            animations, accent);
                }
            }
        } finally {
            Vg.scissorEnd(graphics);
        }
        drawScrollbar(graphics);
        Vg.clearHole();
        drawPreviews(graphics, vector);

        if (removeHint > 0.01f) {
            int hintH = devInt(30);
            int w = VantaText.width("Drop to remove", dev(12), VantaText.Weight.BOLD) + devInt(32);
            int x = panelX + (panelW - w) / 2;
            int y = panelY + panelH - hintH - devInt(18);
            VantaUiTheme.fillSquircle(graphics, x, y, w, hintH, hintH / 2,
                    VantaText.withAlpha(0xFFE5646E, removeHint));
            VantaText.drawCentered(graphics, "Drop to remove", x + w / 2.0f, y + hintH / 2.0f, dev(12),
                    VantaText.withAlpha(0xFFFFFFFF, removeHint), VantaText.Weight.BOLD);
        }
    }

    /** Drawn above everything else so the dragged HUD is never clipped by the panel. */
    public void renderGhost(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float deltaSeconds,
                            boolean animations, int accent) {
        if (ghost == null) return;
        float follow = animations ? 1.0f - (float) Math.exp(-26.0f * deltaSeconds) : 1.0f;
        ghostX += (mouseX - ghostX) * follow;
        ghostY += (mouseY - ghostY) * follow;
        float target = ghostEffectiveScale();
        ghostScale = VantaUiMotion.approach(ghostScale, target, 20.0f, deltaSeconds, animations);

        // A vector chip rather than the real HUD, so it can float above the vector panel.
        int w = Math.max(devInt(56), Math.round(ghost.getWidth() * ghostScale) + devInt(20));
        int h = Math.max(devInt(30), Math.round(ghost.getHeight() * ghostScale) + devInt(14));
        int x = Math.round(ghostX) - w / 2;
        int y = Math.round(ghostY) - h / 2;
        VantaUiTheme.fillSquircle(graphics, x, y, w, h, devInt(10), VantaUiTheme.withAlpha(VantaUiTheme.surface(0xFF101113), 0xE6));
        VantaUiTheme.outlineSquircle(graphics, x, y, w, h, devInt(10), accent, 1);
        VantaText.drawCentered(graphics, ghost.getDisplayName(), x + w / 2.0f, y + h / 2.0f, dev(12.5f),
                VantaUiTheme.surface(0xFFF7F5EF), VantaText.Weight.BOLD);
    }

    /** The on-screen scale the dragged HUD will have once placed. */
    private float ghostEffectiveScale() {
        return ghost == null ? 1.0f
                : ghost.getScale() * (ghostUsesCompensation() ? HudElement.guiScaleCompensation(
                (int) Minecraft.getInstance().getWindow().getGuiScale()) : 1.0f);
    }

    private boolean ghostUsesCompensation() {
        return !(ghost instanceof name.vantaclient.client.hud.VanillaHudElement);
    }

    private void drawPill(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int accent) {
        int w = pillW(), h = pillH();
        boolean hot = pillContains(mouseX, mouseY) || moving;
        VantaUiTheme.fillSquircle(graphics, panelX, panelY + devInt(3), w, h, h / 2, VantaUiTheme.surface(0x33000000));
        VantaUiTheme.fillSquircle(graphics, panelX, panelY, w, h, h / 2,
                VantaUiTheme.surface(hot ? 0xFA1C1D20 : 0xFA101113));
        VantaUiTheme.outlineSquircle(graphics, panelX, panelY, w, h, h / 2,
                hot ? accent : VantaUiTheme.surface(0x2EFFFFFF), 1);
        // A tiny 2x2 grid as the icon.
        int cell = devInt(6), gap = devInt(3);
        int ix = panelX + devInt(16), iy = panelY + (h - cell * 2 - gap) / 2;
        for (int r = 0; r < 2; r++) {
            for (int c = 0; c < 2; c++) {
                VantaUiTheme.fillSquircle(graphics, ix + c * (cell + gap), iy + r * (cell + gap), cell, cell,
                        Math.max(1, cell / 3), r == 0 && c == 0 ? accent : VantaUiTheme.surface(0xFFACAAA4));
            }
        }
        VantaText.draw(graphics, "HUD library", panelX + devInt(36), panelY + h / 2.0f, dev(13),
                VantaUiTheme.surface(0xFFF7F5EF), VantaText.Weight.BOLD);
    }

    private void drawHeader(GuiGraphicsExtractor graphics, int accent) {
        int bx = minimizeX(), by = minimizeY(), bs = devInt(28);
        VantaUiTheme.fillSquircle(graphics, bx, by, bs, bs, bs / 2, VantaUiTheme.surface(0x26FFFFFF));
        Vg.fill(graphics, bx + devInt(8), by + bs / 2, bx + bs - devInt(8), by + bs / 2 + Math.max(1, devInt(2)),
                VantaUiTheme.surface(0xFFD7D5CF));
        int placed = 0;
        int total = 0;
        for (HudElement element : HudManager.getElements()) {
            total++;
            if (element.isPlaced()) placed++;
        }
        VantaText.draw(graphics, "HUD library", panelX + devInt(18), panelY + devInt(26), dev(16),
                VantaUiTheme.surface(0xFFF7F5EF), VantaText.Weight.BOLD);
        VantaText.draw(graphics, placed + " of " + total + " on screen", panelX + devInt(18),
                panelY + devInt(48), dev(12), VantaUiTheme.surface(0xFF6F7581), VantaText.Weight.MEDIUM);
    }

    private void drawSearch(GuiGraphicsExtractor graphics, int accent) {
        int x = panelX + devInt(16);
        int y = panelY + devInt(62);
        int w = panelW - devInt(32);
        int h = devInt(34);
        VantaUiTheme.fillSquircle(graphics, x, y, w, h, devInt(10), VantaUiTheme.surface(0xFF0F1012));
        VantaUiTheme.outlineSquircle(graphics, x, y, w, h, devInt(10),
                searchFocused ? accent : VantaUiTheme.surface(0x26FFFFFF), 1);
        boolean empty = query.isEmpty();
        String text = empty ? "Search HUDs" : VantaText.fit(query, dev(13), VantaText.Weight.MEDIUM,
                w - devInt(28));
        VantaText.draw(graphics, text, x + devInt(14), y + h / 2.0f, dev(13),
                empty ? VantaUiTheme.surface(0xFF6F7581) : VantaUiTheme.surface(0xFFF7F5EF), VantaText.Weight.MEDIUM);
        if (searchFocused && (System.currentTimeMillis() / 500L) % 2L == 0L) {
            int caretX = x + devInt(14) + (empty ? 0 : VantaText.width(text, dev(13), VantaText.Weight.MEDIUM))
                    + devInt(1);
            Vg.fill(graphics, caretX, y + devInt(9), caretX + Math.max(1, devInt(1.5f)), y + h - devInt(9), accent);
        }
    }

    private void drawCard(GuiGraphicsExtractor graphics, HudElement element, int x, int y, int mouseX, int mouseY,
                          float deltaSeconds, boolean animations, int accent) {
        int w = cardW();
        int h = devInt(104);
        boolean over = ghost == null && mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h
                && mouseY >= listTop && mouseY <= listBottom && contains(mouseX, mouseY);
        float amount = VantaUiMotion.approach(hover.getOrDefault(element, 0.0f),
                over || element == pressed ? 1.0f : 0.0f, 16.0f, deltaSeconds, animations);
        hover.put(element, amount);
        boolean placed = element.isPlaced();

        int fill = VantaText.mix(VantaUiTheme.surface(0xFF18191B), VantaUiTheme.surface(0xFF18233A), amount);
        VantaUiTheme.fillSquircle(graphics, x, y, w, h, devInt(12), fill);
        int outline = placed ? VantaUiTheme.withAlpha(accent, 0x80)
                : VantaText.mix(VantaUiTheme.surface(0x1CFFFFFF), VantaUiTheme.withAlpha(accent, 0xB0) , amount);
        VantaUiTheme.outlineSquircle(graphics, x, y, w, h, devInt(12), outline, 1);

        int ix = x + devInt(8);
        int iy = y + devInt(8);
        int iw = w - devInt(16);
        int ih = devInt(56);
        if (Vg.surface()) {
            // The preview itself is GuiGraphicsExtractor art shown through the hole punched for this card.
            VantaUiTheme.outlineSquircle(graphics, ix, iy, iw, ih, 1, VantaUiTheme.surface(0x14FFFFFF), 1);
        } else {
            VantaUiTheme.fillSquircle(graphics, ix, iy, iw, ih, devInt(8), 0xFF0C0D0F);
        }

        float labelSize = dev(12.5f);
        VantaText.draw(graphics, VantaText.fit(element.getDisplayName(), labelSize,
                VantaText.Weight.BOLD, w - devInt(20)), x + devInt(10), y + devInt(78), labelSize,
                VantaUiTheme.surface(0xFFF7F5EF), VantaText.Weight.BOLD);
        String status = placed ? "On screen" : "Click or drag";
        VantaText.draw(graphics, status, x + devInt(10), y + devInt(94), dev(10.5f),
                placed ? accent : VantaUiTheme.surface(0xFF6F7581), VantaText.Weight.MEDIUM);
    }

    private void collectPreview(GuiGraphicsExtractor graphics, HudElement element, int x, int y, boolean vector) {
        int ix = x + devInt(8);
        int iy = y + devInt(8);
        int iw = cardW() - devInt(16);
        int ih = devInt(56);
        previews.add(new Preview(element, ix, iy, iw, ih, listTop, listBottom));
        if (!vector) return;
        int top = Math.max(iy, listTop);
        int bottom = Math.min(iy + ih, listBottom);
        if (bottom > top) Vg.hole(graphics, ix, top, iw, bottom - top);
    }

    private void drawPreviews(GuiGraphicsExtractor graphics, boolean vector) {
        if (previews.isEmpty()) return;
        // Previews draw into the normal GUI layer, so leave the vector surface while they do.
        if (vector) Vg.exit();
        try {
            for (Preview preview : previews) {
                int top = Math.max(preview.y, preview.clipTop);
                int bottom = Math.min(preview.y + preview.h, preview.clipBottom);
                if (bottom <= top) continue;
                graphics.enableScissor(preview.x, top, preview.x + preview.w, bottom);
                try {
                    graphics.fill(preview.x, preview.y, preview.x + preview.w, preview.y + preview.h, 0xFF0C0D0F);
                    HudElement element = preview.element;
                    net.minecraft.world.item.ItemStack icon = element.getLibraryIcon();
                    if (!icon.isEmpty()) {
                        graphics.item(icon, preview.x + (preview.w - 16) / 2,
                                preview.y + (preview.h - 16) / 2);
                    } else {
                        int elementW = Math.max(1, element.getWidth());
                        int elementH = Math.max(1, element.getHeight());
                        float fit = Math.min(1.0f, Math.min((preview.w - devInt(14)) / (float) elementW,
                                (preview.h - devInt(14)) / (float) elementH));
                        element.renderPreview(graphics, preview.x + (preview.w - elementW * fit) / 2.0f,
                                preview.y + (preview.h - elementH * fit) / 2.0f, fit);
                    }
                } finally {
                    graphics.disableScissor();
                }
            }
        } finally {
            if (vector) Vg.enter();
        }
    }

    private void drawScrollbar(GuiGraphicsExtractor graphics) {
        int visible = listBottom - listTop;
        if (contentHeight <= visible) return;
        int trackX = panelX + panelW - devInt(8);
        float ratio = visible / (float) contentHeight;
        int thumbH = Math.max(devInt(24), Math.round(visible * ratio));
        float travel = visible - thumbH;
        float max = contentHeight - visible;
        int thumbY = listTop + Math.round(travel * (max <= 0 ? 0 : scroll / max));
        VantaUiTheme.fillSquircle(graphics, trackX, thumbY, devInt(3), thumbH, devInt(2), VantaUiTheme.surface(0x40FFFFFF));
    }

    // ---- input ------------------------------------------------------------------------------

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        movedByDrag = false;
        if (collapsed) {
            if (!pillContains(mouseX, mouseY)) return false;
            if (button == InputConstants.MOUSE_BUTTON_LEFT) startMove(mouseX, mouseY);
            return true;
        }
        if (!contains(mouseX, mouseY)) {
            searchFocused = false;
            return false;
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return true;
        if (minimizeHit(mouseX, mouseY)) {
            setCollapsed(true);
            return true;
        }
        if (mouseY < panelY + devInt(56)) {
            searchFocused = false;
            startMove(mouseX, mouseY);
            return true;
        }
        int sx = panelX + devInt(16);
        int sy = panelY + devInt(62);
        searchFocused = mouseX >= sx && mouseX <= sx + panelW - devInt(32)
                && mouseY >= sy && mouseY <= sy + devInt(34);
        pressed = cardAt(mouseX, mouseY);
        pressX = mouseX;
        pressY = mouseY;
        return true;
    }

    private void startMove(double mouseX, double mouseY) {
        moving = true;
        grabX = mouseX - panelX;
        grabY = mouseY - panelY;
        pressX = mouseX;
        pressY = mouseY;
    }

    private HudElement cardAt(double mouseX, double mouseY) {
        if (mouseY < listTop || mouseY > listBottom) return null;
        int cardH = devInt(104);
        for (Entry entry : entries) {
            if (entry.heading != null) continue;
            int y = listTop + entry.y - Math.round(scroll);
            if (mouseY < y || mouseY > y + cardH) continue;
            if (mouseX >= cardX(false) && mouseX <= cardX(false) + cardW()) return entry.left;
            if (entry.right != null && mouseX >= cardX(true) && mouseX <= cardX(true) + cardW()) {
                return entry.right;
            }
        }
        return null;
    }

    /**
     * Pointer moved with the button held. Returns true once an unplaced HUD has been carried out of the
     * panel and placed, so the editor can carry on dragging it in place.
     */
    public boolean mouseDragged(double mouseX, double mouseY) {
        if (moving) {
            if (Math.hypot(mouseX - pressX, mouseY - pressY) >= DRAG_THRESHOLD) movedByDrag = true;
            if (movedByDrag) {
                posX = (int) Math.round(mouseX - grabX);
                posY = (int) Math.round(mouseY - grabY);
            }
            return true;
        }
        if (ghost == null) {
            if (pressed == null || pressed.isPlaced()) return false;
            if (Math.hypot(mouseX - pressX, mouseY - pressY) < DRAG_THRESHOLD) return false;
            ghost = pressed;
            ghostPlaced = false;
            ghostX = (float) pressX;
            ghostY = (float) pressY;
            int w = Math.max(1, ghost.getWidth());
            int h = Math.max(1, ghost.getHeight());
            ghostScale = Math.min(1.0f, Math.min((cardW() - devInt(30)) / (float) w,
                    devInt(42) / (float) h));
            pressed = null;
        }
        if (mouseX > panelX + panelW + dev(6)) {
            HudElement element = ghost;
            int w = Math.max(1, Math.round(element.getWidth() * ghostScale));
            int h = Math.max(1, Math.round(element.getHeight() * ghostScale));
            ghost = null;
            // Place where the ghost is now, then let the normal drag take over from the cursor.
            HudManager.place(element, Math.round(ghostX) - w / 2, Math.round(ghostY) - h / 2);
            HudMouseHandler.startDragging(element, mouseX, mouseY);
            ghostPlaced = true;
            return true;
        }
        return true;
    }

    /** Pointer released. Returns true if the release belonged to the library. */
    public boolean mouseReleased(double mouseX, double mouseY, int screenWidth, int screenHeight) {
        ghostPlaced = false;
        if (moving) {
            moving = false;
            if (movedByDrag) savePosition();
            else if (collapsed) setCollapsed(false);
            movedByDrag = false;
            return true;
        }
        HudElement clicked = pressed;
        pressed = null;
        if (ghost != null) {
            ghost = null; // Released over the panel: nothing is placed.
            return true;
        }
        HudElement dragging = HudMouseHandler.getDragging();
        if (dragging != null && dragging.isPlaced() && contains(mouseX, mouseY)) {
            HudMouseHandler.release();
            HudManager.remove(dragging);
            if (HudSettingsPanel.getSelected() == dragging) HudSettingsPanel.clear();
            return true;
        }
        if (clicked != null && contains(mouseX, mouseY)
                && Math.hypot(mouseX - pressX, mouseY - pressY) < DRAG_THRESHOLD) {
            if (!clicked.isPlaced()) {
                int w = Math.max(1, clicked.getHitboxWidth());
                int h = Math.max(1, clicked.getHitboxHeight());
                HudManager.place(clicked, (screenWidth - w) / 2, (screenHeight - h) / 2);
            }
            HudSettingsPanel.setSelected(clicked);
            return true;
        }
        return clicked != null;
    }

    /** True while the held press has carried a HUD out of the library, so the editor shouldn't select it. */
    public boolean placedByDrag() {
        return ghostPlaced;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (!contains(mouseX, mouseY)) return false;
        float max = Math.max(0, contentHeight - (listBottom - listTop));
        scrollTarget = Math.max(0, Math.min(max, scrollTarget - (float) amount * devInt(56)));
        return true;
    }

    public boolean charTyped(int codepoint) {
        if (!searchFocused || Character.isISOControl(codepoint)) return false;
        if (query.length() >= 32) return true;
        query += new String(Character.toChars(codepoint));
        scrollTarget = 0;
        return true;
    }

    public boolean keyPressed(int keyCode) {
        if (!searchFocused) return false;
        if (keyCode == 259) { // backspace
            if (!query.isEmpty()) query = query.substring(0, query.length() - 1);
            return true;
        }
        if (keyCode == 256) { // escape leaves the field first
            searchFocused = false;
            return true;
        }
        if (keyCode == 257 || keyCode == 335) { // enter
            searchFocused = false;
            return true;
        }
        return false;
    }

    public void clear() {
        pressed = null;
        ghost = null;
        ghostPlaced = false;
        hover.clear();
    }
}
