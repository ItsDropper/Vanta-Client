package name.vantaclient.client.hudeditor;

import net.minecraft.client.Minecraft;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;

/** Selection, undo history and arrange operations for the HUD editor. */
public final class HudEditState {
    private record Saved(HudElement element, float x, float y, float scale, boolean placed) {}

    private static final int HISTORY_LIMIT = 60;
    private static final List<HudElement> SELECTION = new ArrayList<>();
    private static final Deque<List<Saved>> UNDO = new ArrayDeque<>();
    private static final Deque<List<Saved>> REDO = new ArrayDeque<>();
    private static HudElement lastPanelSelected;

    private HudEditState() {}

    // ------------------------------------------------------------------ selection

    public static List<HudElement> selection() { return SELECTION; }

    public static boolean isSelected(HudElement element) { return SELECTION.contains(element); }

    /** Mirrors selections made through the settings panel or the library into this state. */
    public static void syncFromPanel() {
        HudElement panel = HudSettingsPanel.getSelected();
        if (panel != null && !SELECTION.contains(panel) && SELECTION.size() < 2) {
            SELECTION.clear();
            SELECTION.add(panel);
        } else if (panel == null && lastPanelSelected != null && SELECTION.size() == 1
                && SELECTION.get(0) == lastPanelSelected) {
            SELECTION.clear();
        }
        lastPanelSelected = panel;
    }

    public static void select(HudElement element, boolean additive) {
        if (!additive) SELECTION.clear();
        if (additive && SELECTION.contains(element)) SELECTION.remove(element);
        else if (!SELECTION.contains(element)) SELECTION.add(element);
        refreshPanel();
    }

    public static void setSelection(List<HudElement> elements, boolean additive) {
        if (!additive) SELECTION.clear();
        for (HudElement element : elements) if (!SELECTION.contains(element)) SELECTION.add(element);
        refreshPanel();
    }

    public static void clearSelection() {
        SELECTION.clear();
        refreshPanel();
    }

    public static void selectAll() {
        SELECTION.clear();
        for (HudElement element : HudManager.getElements()) if (element.isPlaced()) SELECTION.add(element);
        refreshPanel();
    }

    private static void refreshPanel() {
        if (SELECTION.size() == 1) HudSettingsPanel.setSelected(SELECTION.get(0));
        else HudSettingsPanel.clear();
        lastPanelSelected = HudSettingsPanel.getSelected();
    }

    public static void reset() {
        SELECTION.clear();
        UNDO.clear();
        REDO.clear();
        lastPanelSelected = null;
    }

    // ------------------------------------------------------------------ history

    private static List<Saved> capture() {
        List<Saved> saved = new ArrayList<>();
        for (HudElement element : HudManager.getElements()) {
            saved.add(new Saved(element, element.getXPercent(), element.getYPercent(),
                    element.getScale(), element.isPlaced()));
        }
        return saved;
    }

    /** Records the current layout so the next change can be undone. */
    public static void pushUndo() {
        UNDO.push(capture());
        while (UNDO.size() > HISTORY_LIMIT) UNDO.removeLast();
        REDO.clear();
    }

    /** Drops the newest undo entry, used when a drag turned out not to move anything. */
    public static void discardUndo() {
        if (!UNDO.isEmpty()) UNDO.pop();
    }

    public static boolean canUndo() { return !UNDO.isEmpty(); }

    public static boolean canRedo() { return !REDO.isEmpty(); }

    public static void undo() {
        if (UNDO.isEmpty()) return;
        REDO.push(capture());
        apply(UNDO.pop());
    }

    public static void redo() {
        if (REDO.isEmpty()) return;
        UNDO.push(capture());
        apply(REDO.pop());
    }

    private static void apply(List<Saved> saved) {
        for (Saved s : saved) {
            if (s.element().isPlaced() != s.placed()) s.element().setPlaced(s.placed());
            s.element().restoreLayout(s.x(), s.y(), s.scale());
            s.element().savePosition();
        }
        HudManager.refreshVisibleElements();
        SELECTION.removeIf(element -> !element.isPlaced());
        refreshPanel();
    }

    // ------------------------------------------------------------------ arrange

    public enum Align { LEFT, CENTER, RIGHT, TOP, MIDDLE, BOTTOM }

    private static int offX(HudElement e) { return e.getHitboxX() - e.getX(); }

    private static int offY(HudElement e) { return e.getHitboxY() - e.getY(); }

    private static void place(HudElement e, int hitX, int hitY) {
        e.move(hitX - offX(e), hitY - offY(e), false);
        e.savePosition();
    }

    /** Aligns the selection to its own bounds, or to the screen when only one element is selected. */
    public static void align(Align mode) {
        if (SELECTION.isEmpty()) return;
        pushUndo();
        Minecraft mc = Minecraft.getInstance();
        int rx, ry, rw, rh;
        if (SELECTION.size() == 1) {
            rx = 0;
            ry = 0;
            rw = mc.getWindow().getGuiScaledWidth();
            rh = mc.getWindow().getGuiScaledHeight();
        } else {
            int x1 = Integer.MAX_VALUE, y1 = Integer.MAX_VALUE, x2 = Integer.MIN_VALUE, y2 = Integer.MIN_VALUE;
            for (HudElement e : SELECTION) {
                x1 = Math.min(x1, e.getHitboxX());
                y1 = Math.min(y1, e.getHitboxY());
                x2 = Math.max(x2, e.getHitboxX() + e.getHitboxWidth());
                y2 = Math.max(y2, e.getHitboxY() + e.getHitboxHeight());
            }
            rx = x1;
            ry = y1;
            rw = x2 - x1;
            rh = y2 - y1;
        }
        for (HudElement e : new ArrayList<>(SELECTION)) {
            int x = e.getHitboxX(), y = e.getHitboxY();
            int w = e.getHitboxWidth(), h = e.getHitboxHeight();
            switch (mode) {
                case LEFT -> x = rx;
                case CENTER -> x = rx + (rw - w) / 2;
                case RIGHT -> x = rx + rw - w;
                case TOP -> y = ry;
                case MIDDLE -> y = ry + (rh - h) / 2;
                case BOTTOM -> y = ry + rh - h;
            }
            place(e, x, y);
        }
    }

    /** Spreads three or more elements evenly between the outermost two. */
    public static void distribute(boolean horizontal) {
        if (SELECTION.size() < 3) return;
        pushUndo();
        List<HudElement> sorted = new ArrayList<>(SELECTION);
        sorted.sort(Comparator.comparingInt(e -> horizontal ? e.getHitboxX() : e.getHitboxY()));
        HudElement first = sorted.get(0), last = sorted.get(sorted.size() - 1);
        int start = horizontal ? first.getHitboxX() : first.getHitboxY();
        int end = horizontal ? last.getHitboxX() + last.getHitboxWidth() : last.getHitboxY() + last.getHitboxHeight();
        int total = 0;
        for (HudElement e : sorted) total += horizontal ? e.getHitboxWidth() : e.getHitboxHeight();
        float gap = (end - start - total) / (float) (sorted.size() - 1);
        float cursor = start;
        for (HudElement e : sorted) {
            if (horizontal) place(e, Math.round(cursor), e.getHitboxY());
            else place(e, e.getHitboxX(), Math.round(cursor));
            cursor += (horizontal ? e.getHitboxWidth() : e.getHitboxHeight()) + gap;
        }
    }

    public static void nudge(int dx, int dy) {
        if (SELECTION.isEmpty()) return;
        pushUndo();
        for (HudElement e : SELECTION) {
            e.move(e.getX() + dx, e.getY() + dy, false);
            e.savePosition();
        }
    }

    public static void deleteSelection() {
        if (SELECTION.isEmpty()) return;
        pushUndo();
        for (HudElement e : new ArrayList<>(SELECTION)) HudManager.remove(e);
        SELECTION.clear();
        refreshPanel();
    }
}
