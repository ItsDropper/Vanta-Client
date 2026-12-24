package name.vantaclient.legacy;

import dev.xavier.stein.loader.api.HudElement;
import dev.xavier.stein.loader.api.HudPlacement;
import dev.xavier.stein.loader.api.Render;
import java.util.function.Function;

/** One line of text on the Stein HUD grid. A null line hides the element. */
final class TextElement implements HudElement {
    private static final int COLOR = 0xFFFFFFFF;

    private final String id;
    private final String name;
    private final int row;
    private final Function<Boolean, String> line;
    private String text = "";
    private int width;

    TextElement(String id, String name, int row, Function<Boolean, String> line) {
        this.id = "vantahud." + id;
        this.name = name;
        this.row = row;
        this.line = line;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public boolean layout(boolean preview, float partialTicks) {
        String next = line.apply(preview);
        if (next == null) {
            return false;
        }
        text = next;
        width = Render.textWidth(text);
        return true;
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return Render.fontHeight();
    }

    @Override
    public void draw(boolean alignRight, float partialTicks) {
        Render.text(text, 0, 0, COLOR, true);
    }

    @Override
    public HudPlacement defaultPlacement() {
        return new HudPlacement(0, 0, 4, 40 + row * 14, 1.0F, false, false);
    }

    @Override
    public float defaultBackground() {
        return 0.35F;
    }
}
