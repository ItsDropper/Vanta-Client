package name.vantaclient.client.gui.nvg;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Vector-rendered Mods page mock-up used to judge NanoVG text and shape quality against GuiGraphicsExtractor. */
public final class NanoVgSpikeScreen extends Screen {
    private static final String[] CHIPS = {"All", "Favorites", "Performance", "HUD", "Utility", "Quality of Life", "Other"};
    private static final String[] MODS = {"Anchor Optimizer", "AppleSkin", "Client Side Crystals", "CommandKeys",
            "Cubes Without Borders", "Dynamic FPS", "EntityCulling", "Marlow's Crystal Optimizer"};

    public NanoVgSpikeScreen() {
        super(Component.literal("Vanta NanoVG spike"));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float delta = graphics.partialTicks();
        super.extractRenderState(graphics);
        NanoVgContext.queue(NanoVgSpikeScreen::draw);
    }

    private static void draw(NanoVgContext c) {
        float vw = c.viewWidth();
        float vh = c.viewHeight();
        float pw = Math.min(vw - 40, 900), ph = Math.min(vh - 40, 560);
        float px = (vw - pw) / 2, py = (vh - ph) / 2;
        c.shadow(px, py, pw, ph, 14, 18, 0xB0000000);
        c.roundRect(px, py, pw, ph, 14, 0xF217181A);
        c.roundRect(px, py, 190, ph, 14, 0xFF111214);
        c.outline(px, py, pw, ph, 14, 1, 0x33FFFFFF);
        c.text("VANTA", px + 24, py + 34, 20, NanoVgContext.BOLD, 0xFFF8F6F0);
        c.text("CLIENT", px + 94, py + 38, 11, NanoVgContext.MEDIUM, 0xFF4E8CFF);
        String[] nav = {"Mods", "Profiles", "Keybinds", "Themes", "Preferences"};
        for (int i = 0; i < nav.length; i++) {
            float y = py + 80 + i * 34;
            if (i == 0) c.roundRect(px + 12, y - 14, 166, 28, 8, 0xFF252628);
            c.text(nav[i], px + 40, y, 13, NanoVgContext.MEDIUM, i == 0 ? 0xFFF8F6F0 : 0xFFB6B4AE);
            c.roundRect(px + 20, y - 4, 8, 8, 2, i == 0 ? 0xFF4E8CFF : 0xFF535456);
        }
        c.text("Mods", px + 214, py + 34, 22, NanoVgContext.BOLD, 0xFFF8F6F0);
        float cx = px + 214;
        for (int i = 0; i < CHIPS.length; i++) {
            float w = CHIPS[i].length() * 7.2f + 28;
            if (i == 0) c.gradientRoundRect(cx, py + 62, w, 28, 12, 0xFF5B97FF, 0xFF3D73E0);
            else {
                c.roundRect(cx, py + 62, w, 28, 12, 0xFF1D1E20);
                c.outline(cx, py + 62, w, 28, 12, 1, 0x30FFFFFF);
            }
            c.textCentered(CHIPS[i], cx + w / 2, py + 76, 13, NanoVgContext.MEDIUM, 0xFFF4F2EC);
            cx += w + 8;
        }
        c.text("26 mods  ·  7 enabled", px + 214, py + 116, 12, NanoVgContext.REGULAR, 0xFF7C879B);
        for (int i = 0; i < MODS.length; i++) {
            float x = px + 214 + (i % 3) * 226, y = py + 136 + (i / 3) * 130;
            c.shadow(x, y, 212, 116, 10, 10, 0x60000000);
            c.roundRect(x, y, 212, 116, 10, 0xFF1C1D1F);
            c.outline(x, y, 212, 116, 10, 1, 0x2AFFFFFF);
            c.roundRect(x + 82, y + 14, 48, 48, 10, i % 2 == 0 ? 0xFF1E5E54 : 0xFF23406E);
            c.textCentered(MODS[i], x + 106, y + 84, 13, NanoVgContext.MEDIUM, 0xFFF4F2EC);
            c.disc(x + 196, y + 16, 3.5f, i % 3 == 1 ? 0xFF5A6479 : 0xFF4E8CFF);
        }
    }
}
