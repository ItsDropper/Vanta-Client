package name.vantaclient.client.hudeditor;

import name.vantaclient.client.config.VantaClientPreferences;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Pointer handling for the HUD editor: dragging, group moves, smart guides and corner resizing. */
public class HudMouseHandler {
    private static final int GUIDE_THRESHOLD = 5;

    private static HudElement dragging;
    private static final Map<HudElement, int[]> groupStart = new IdentityHashMap<>();
    private static int offsetX;
    private static int offsetY;
    private static double startX;
    private static double startY;
    private static boolean moved;
    private static HudElement hovered;
    private static boolean undoPushed;

    /** Alignment guides to draw while dragging, in GUI pixels. */
    private static final List<Integer> GUIDES_X = new ArrayList<>();
    private static final List<Integer> GUIDES_Y = new ArrayList<>();

    // Corner resize state.
    private static HudElement resizing;
    private static int corner;
    private static float resizeStartScale;
    private static int resizeStartW;
    private static int anchorX, anchorY;

    public static void startDragging(HudElement element, double mouseX, double mouseY) {
        dragging = element;
        offsetX = (int) mouseX - element.getX();
        offsetY = (int) mouseY - element.getY();
        startX = mouseX;
        startY = mouseY;
        moved = false;
        undoPushed = false;
        groupStart.clear();
        if (HudEditState.isSelected(element) && HudEditState.selection().size() > 1) {
            for (HudElement other : HudEditState.selection()) {
                groupStart.put(other, new int[]{other.getX(), other.getY()});
            }
        }
    }

    public static void drag(double mouseX, double mouseY) {
        if (resizing != null) {
            resize(mouseX, mouseY);
            return;
        }
        if (dragging == null) return;
        if (!moved && Math.abs(mouseX - startX) <= 3 && Math.abs(mouseY - startY) <= 3) return;
        if (!undoPushed) {
            HudEditState.pushUndo();
            undoPushed = true;
        }
        moved = true;

        int targetX = (int) mouseX - offsetX;
        int targetY = (int) mouseY - offsetY;
        VantaClientPreferences preferences = VantaClientPreferences.get();
        GUIDES_X.clear();
        GUIDES_Y.clear();
        int hitDx = dragging.getHitboxX() - dragging.getX();
        int hitDy = dragging.getHitboxY() - dragging.getY();
        int w = dragging.getHitboxWidth(), h = dragging.getHitboxHeight();
        boolean snappedX = false, snappedY = false;
        if (!altHeld) {
            int[] sx = snapAxis(targetX + hitDx, w, true);
            if (sx != null) { targetX += sx[0]; snappedX = true; GUIDES_X.add(sx[1]); }
            int[] sy = snapAxis(targetY + hitDy, h, false);
            if (sy != null) { targetY += sy[0]; snappedY = true; GUIDES_Y.add(sy[1]); }
        }
        if (preferences.hudSnapToGrid) {
            int grid = preferences.hudGridSize;
            if (!snappedX) targetX = Math.round(targetX / (float) grid) * grid;
            if (!snappedY) targetY = Math.round(targetY / (float) grid) * grid;
        }

        dragging.move(targetX, targetY, false);
        for (Map.Entry<HudElement, int[]> entry : groupStart.entrySet()) {
            if (entry.getKey() == dragging) continue;
            // Followers keep their offset from where the drag began.
            entry.getKey().move(entry.getValue()[0] + (dragging.getX() - groupStart.get(dragging)[0]),
                    entry.getValue()[1] + (dragging.getY() - groupStart.get(dragging)[1]), false);
        }
    }

    /** Offsets that snap a span to another element or the screen; null when nothing is close. */
    private static int[] snapAxis(int start, int length, boolean horizontal) {
        Minecraft mc = Minecraft.getInstance();
        int screen = horizontal ? mc.getWindow().getGuiScaledWidth() : mc.getWindow().getGuiScaledHeight();
        List<Integer> lines = new ArrayList<>();
        lines.add(0);
        lines.add(screen / 2);
        lines.add(screen);
        for (HudElement other : HudManager.getElements()) {
            if (other == dragging || !other.isPlaced() || groupStart.containsKey(other)) continue;
            int a = horizontal ? other.getHitboxX() : other.getHitboxY();
            int len = horizontal ? other.getHitboxWidth() : other.getHitboxHeight();
            lines.add(a);
            lines.add(a + len / 2);
            lines.add(a + len);
        }
        int[] mine = {start, start + length / 2, start + length};
        int best = GUIDE_NONE;
        int bestLine = 0;
        for (int line : lines) {
            for (int edge : mine) {
                int diff = line - edge;
                if (Math.abs(diff) <= GUIDE_THRESHOLD && Math.abs(diff) < Math.abs(best)) {
                    best = diff;
                    bestLine = line;
                }
            }
        }
        return best == GUIDE_NONE ? null : new int[]{best, bestLine};
    }

    private static final int GUIDE_NONE = Integer.MAX_VALUE;

    private static boolean altHeld;

    /** Holding Alt while dragging turns smart-guide snapping off. */
    public static void setAltDown(boolean down) { altHeld = down; }

    // ------------------------------------------------------------------ resizing

    /** Corner handle under the pointer for a selected element: 0 top-left, 1 top-right, 2 bottom-left, 3 bottom-right; -1 if none. */
    public static int handleAt(HudElement element, double mouseX, double mouseY, int radius) {
        int x = element.getHitboxX(), y = element.getHitboxY();
        int w = element.getHitboxWidth(), h = element.getHitboxHeight();
        int[][] corners = {{x, y}, {x + w, y}, {x, y + h}, {x + w, y + h}};
        for (int i = 0; i < 4; i++) {
            if (Math.abs(mouseX - corners[i][0]) <= radius && Math.abs(mouseY - corners[i][1]) <= radius) return i;
        }
        return -1;
    }

    public static void startResize(HudElement element, int cornerIndex) {
        resizing = element;
        corner = cornerIndex;
        resizeStartScale = element.getScale();
        resizeStartW = Math.max(1, element.getHitboxWidth());
        boolean left = (cornerIndex & 1) == 0;
        boolean top = cornerIndex < 2;
        anchorX = left ? element.getHitboxX() + element.getHitboxWidth() : element.getHitboxX();
        anchorY = top ? element.getHitboxY() + element.getHitboxHeight() : element.getHitboxY();
        HudEditState.pushUndo();
        moved = true;
    }

    private static void resize(double mouseX, double mouseY) {
        boolean left = (corner & 1) == 0;
        boolean top = corner < 2;
        double distance = left ? anchorX - mouseX : mouseX - anchorX;
        float ratio = (float) Math.max(0.1, distance / resizeStartW);
        resizing.setScale(resizeStartScale * ratio);
        int w = resizing.getHitboxWidth(), h = resizing.getHitboxHeight();
        int hitX = left ? anchorX - w : anchorX;
        int hitY = top ? anchorY - h : anchorY;
        resizing.move(hitX - (resizing.getHitboxX() - resizing.getX()),
                hitY - (resizing.getHitboxY() - resizing.getY()), false);
        HudElement.advanceLayoutRevision();
    }

    public static boolean isResizing() { return resizing != null; }

    // ------------------------------------------------------------------ release / hover

    public static void release() {
        if (moved) {
            if (dragging != null) dragging.savePosition();
            for (HudElement element : groupStart.keySet()) element.savePosition();
            if (resizing != null) resizing.savePosition();
        } else if (undoPushed) {
            HudEditState.discardUndo();
        }
        dragging = null;
        resizing = null;
        groupStart.clear();
        GUIDES_X.clear();
        GUIDES_Y.clear();
        moved = false;
        undoPushed = false;
    }

    public static void updateHover(double mouseX, double mouseY) {
        hovered = null;
        List<HudElement> elements = HudManager.getElements();
        // Rendering is forward-order, so the last overlapping element is visually on top.
        for (int index = elements.size() - 1; index >= 0; index--) {
            HudElement element = elements.get(index);
            if (element.isPlaced() && element.isHovered(mouseX, mouseY)) {
                hovered = element;
                return;
            }
        }
    }

    public static List<Integer> guidesX() { return GUIDES_X; }

    public static List<Integer> guidesY() { return GUIDES_Y; }

    /** The element currently being dragged, or null. */
    public static HudElement getDragging() { return dragging; }

    public static boolean hasMoved() { return moved; }

    public static HudElement getHovered() { return hovered; }
}
