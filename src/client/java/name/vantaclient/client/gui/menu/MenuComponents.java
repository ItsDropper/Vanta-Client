package name.vantaclient.client.gui.menu;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.framework.VantaUiNode;
import name.vantaclient.client.gui.menu.MenuIcons.Icon;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.function.Supplier;

/** Hand-drawn building blocks shared by the menu pages. */
public final class MenuComponents {
    private MenuComponents() {}

    public static final Identifier LOGO =
            Identifier.fromNamespaceAndPath("vanta", "textures/gui/title/mark_small.png");


    private static void focusRing(GuiGraphicsExtractor g, VantaUiNode.PaintState st, int x, int y, int w, int h, int r) {
        if (st.focused()) MenuTheme.outline(g, x - 1, y - 1, w + 2, h + 2, r + 1, MenuTheme.alpha(MenuTheme.accent(), 235));
    }

    // ---- chrome ------------------------------------------------------------------------------

    public static VantaUiNode iconButton(Icon icon, String tooltip, boolean enabled, Runnable action) {
        VantaUiNode node = VantaUiNode.canvas((g, font, x, y, w, h, st) -> {
            if (enabled && st.hover() > 0.01f) MenuTheme.fill(g, x, y, w, h, 10, MenuTheme.alpha(MenuTheme.wash(), Math.round(26 * st.hover())));
            int color = !enabled ? MenuTheme.t(0xFF404143) : st.hovered() ? MenuTheme.ink() : MenuTheme.textDim();
            MenuIcons.draw(g, icon, x + (w - 18) / 2, y + (h - 18) / 2, 18, color);
            if (enabled) focusRing(g, st, x, y, w, h, 10);
        }).size(36, 36).tooltip(tooltip == null ? "" : tooltip).enabled(enabled);
        if (enabled && action != null) node.onClick(action);
        return node;
    }

    // The selection pill glides between items instead of jumping: the selected item draws it at an
    // eased offset from where the previous selection was, so rebuilds on navigation stay continuous.
    private static float pillY = Float.NaN;
    private static long pillStamp;

    private static float glidingPillY(float targetY) {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - pillStamp) / 1_000_000_000.0f);
        boolean stale = pillStamp == 0L || now - pillStamp > 400_000_000L || Float.isNaN(pillY)
                || Math.abs(pillY - targetY) > 900f;
        pillStamp = now;
        if (stale) {
            pillY = targetY;
        } else if (VantaClientPreferences.get().animations) {
            pillY += (targetY - pillY) * (1.0f - (float) Math.exp(-dt * 16.0f));
            if (Math.abs(targetY - pillY) < 0.25f) pillY = targetY;
        } else {
            pillY = targetY;
        }
        return pillY;
    }

    public static VantaUiNode navItem(Icon icon, String label, boolean selected, Runnable action) {
        return VantaUiNode.canvas((g, font, x, y, w, h, st) -> {
            if (selected) {
                int py = Math.round(glidingPillY(y));
                int accent = MenuTheme.accent();
                MenuTheme.fill(g, x, py, w, h, 13, MenuTheme.alpha(accent, 34));
                name.vantaclient.client.gui.nvg.Vg.light(g, x, py, w, h, 13, x, py + h / 2.0f, w, 0,
                        MenuTheme.alpha(accent, 90));
                name.vantaclient.client.gui.nvg.Vg.light(g, x, py, w, h, 13, x, py + h / 2.0f, w * 0.9f, 1.25f,
                        MenuTheme.alpha(accent, 255));
                MenuTheme.outline(g, x, py, w, h, 13, MenuTheme.t(0x1FFFFFFF));
            } else if (st.hover() > 0.01f) {
                MenuTheme.fill(g, x, y, w, h, 13, MenuTheme.alpha(MenuTheme.wash(), Math.round(16 * st.hover())));
            }
            int color = selected || st.hovered() ? MenuTheme.ink() : MenuTheme.textDim();
            MenuIcons.draw(g, icon, x + 14, y + (h - 18) / 2, 18, color);
            MenuTheme.text(g, font, label, x + 44, y + h / 2, color, MenuTheme.FONT_MEDIUM);
            focusRing(g, st, x, y, w, h, 13);
        }).height(42).onClick(action);
    }

    public static VantaUiNode groupHeader(String label, boolean expanded, Runnable action) {
        return VantaUiNode.canvas((g, font, x, y, w, h, st) -> {
            MenuTheme.text(g, font, label, x + 8, y + h / 2,
                    st.hovered() ? MenuTheme.textDim() : MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
            MenuIcons.draw(g, expanded ? Icon.CHEVRON_DOWN : Icon.CHEVRON_UP, x + w - 24, y + (h - 16) / 2, 16,
                    MenuTheme.textMuted());
            focusRing(g, st, x, y, w, h, 8);
        }).height(30).onClick(action);
    }

    public static VantaUiNode brand() {
        return VantaUiNode.canvas((g, font, x, y, w, h, st) -> {
            int logoW = 28;
            int logoH = 28;
            int vantaWidth = MenuTheme.width(font, "VANTA", MenuTheme.FONT_HEADING);
            int clientWidth = MenuTheme.width(font, "CLIENT", MenuTheme.FONT_SMALL);
            int total = logoW + 10 + vantaWidth + 6 + clientWidth;
            int left = x + Math.max(0, (w - total) / 2);
            int cy = y + h / 2;
            if (!name.vantaclient.client.gui.nvg.Vg.texture(g, LOGO, left, cy - logoH / 2, logoW, logoH, 1.0f)) {
                g.blit(RenderPipelines.GUI_TEXTURED, LOGO, left, cy - logoH / 2, 0.0f, 0.0f, logoW, logoH,
                        256, 256, 256, 256);
            }
            MenuTheme.text(g, font, "VANTA", left + logoW + 10, cy, MenuTheme.ink(), MenuTheme.FONT_HEADING);
            // Same baseline as VANTA: cap centre of the 11px label sits 5 units below the heading's.
            MenuTheme.text(g, font, "CLIENT", left + logoW + 16 + vantaWidth, cy + 5,
                    MenuTheme.accent(), MenuTheme.FONT_SMALL);
        }).height(60);
    }

    public static VantaUiNode footer(String name, String detail, Runnable infoAction) {
        VantaUiNode root = VantaUiNode.row(8, 0).height(52).align(VantaUiNode.Alignment.CENTER);
        root.add(VantaUiNode.canvas((g, font, x, y, w, h, st) -> {
            int size = 38;
            int top = y + (h - size) / 2;
            MenuTheme.fill(g, x + 6, top, size, size, 11, MenuTheme.alpha(MenuTheme.accent(), 60));
            String initial = name == null || name.isBlank() ? "?" : name.substring(0, 1).toUpperCase();
            MenuTheme.textCentered(g, font, initial, x + 6 + size / 2, top + size / 2,
                    MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
            String shownName = MenuTheme.fit(font, name, w - size - 20, MenuTheme.FONT_MEDIUM);
            MenuTheme.text(g, font, shownName, x + size + 16, y + h / 2 - 8, MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
            MenuTheme.text(g, font, MenuTheme.fit(font, detail, w - size - 20, MenuTheme.FONT_SMALL),
                    x + size + 16, y + h / 2 + 8, MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
        }).height(52).flex(1));
        root.add(iconButton(Icon.INFO, "About this client", true, infoAction));
        return root;
    }

    // ---- buttons -----------------------------------------------------------------------------

    public static int chipWidth(Font font, Icon icon, String label) {
        return 14 + (icon == null ? 0 : 22) + MenuTheme.width(font, label, MenuTheme.FONT_MEDIUM) + 14;
    }

    public static VantaUiNode chip(Font font, Icon icon, String label, boolean selected, Runnable action) {
        int width = chipWidth(font, icon, label);
        return VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            int accent = MenuTheme.accent();
            if (selected) {
                MenuTheme.accentFill(g, x, y, w, h, 12, st.hover());
            } else {
                MenuTheme.fill(g, x, y, w, h, 12, MenuTheme.mix(MenuTheme.card(), MenuTheme.cardHover(), st.hover()));
                MenuTheme.outline(g, x, y, w, h, 12, MenuTheme.mix(MenuTheme.borderRest(), MenuTheme.borderHover(), st.hover()));
            }
            int color = selected ? 0xFFFFFFFF : st.hovered() ? MenuTheme.ink() : MenuTheme.t(0xFFD8D6D0);
            int textX = x + 14;
            if (icon != null) {
                MenuIcons.draw(g, icon, x + 12, y + (h - 16) / 2, 16, color);
                textX = x + 34;
            }
            MenuTheme.text(g, f, label, textX, y + h / 2, color, MenuTheme.FONT_MEDIUM);
            focusRing(g, st, x, y, w, h, 12);
        }).size(width, 34).onClick(action);
    }

    /** Text button; {@code filled} uses the accent, otherwise a dark outlined style. */
    public static VantaUiNode button(Font font, String label, Icon icon, boolean filled, Runnable action) {
        int width = 28 + (icon == null ? 0 : 24) + MenuTheme.width(font, label, MenuTheme.FONT_MEDIUM);
        return VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            int accent = MenuTheme.accent();
            if (filled) {
                MenuTheme.accentFill(g, x, y, w, h, 12, st.hover());
            } else {
                MenuTheme.fill(g, x, y, w, h, 12, MenuTheme.mix(MenuTheme.card(), MenuTheme.cardHover(), st.hover()));
                MenuTheme.outline(g, x, y, w, h, 12, MenuTheme.mix(MenuTheme.borderRest(), MenuTheme.borderHover(), st.hover()));
            }
            int color = filled ? 0xFFFFFFFF : st.hovered() ? MenuTheme.ink() : MenuTheme.textDim();
            int labelWidth = MenuTheme.width(f, label, MenuTheme.FONT_MEDIUM);
            int contentWidth = labelWidth + (icon == null ? 0 : 24);
            int left = x + (w - contentWidth) / 2;
            if (icon != null) {
                MenuIcons.draw(g, icon, left, y + (h - 16) / 2, 16, color);
                left += 24;
            }
            MenuTheme.text(g, f, label, left, y + h / 2, color, MenuTheme.FONT_MEDIUM);
            focusRing(g, st, x, y, w, h, 12);
        }).size(width, 38).onClick(action);
    }

    /** A value button such as the key currently bound to an action. */
    public static VantaUiNode valueButton(Supplier<String> text, Supplier<Boolean> active,
                                          Supplier<Boolean> danger, Runnable action) {
        return VantaUiNode.canvas((g, font, x, y, w, h, st) -> {
            boolean isActive = Boolean.TRUE.equals(active.get());
            boolean isDanger = Boolean.TRUE.equals(danger.get());
            int accent = MenuTheme.accent();
            MenuTheme.fill(g, x, y, w, h, 10, st.hovered() ? MenuTheme.cardHover() : MenuTheme.field());
            MenuTheme.outline(g, x, y, w, h, 10,
                    isActive ? accent : isDanger ? MenuTheme.DANGER : st.hovered() ? MenuTheme.borderHover() : MenuTheme.t(0x33FFFFFF));
            String shown = MenuTheme.fit(font, text.get(), w - 20, MenuTheme.FONT_MEDIUM);
            MenuTheme.textCentered(g, font, shown, x + w / 2, y + h / 2,
                    isActive ? accent : MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
            focusRing(g, st, x, y, w, h, 10);
        }).height(32).onClick(action);
    }

    // ---- rows and sections -------------------------------------------------------------------

    public static VantaUiNode sectionTitle(String label) {
        return VantaUiNode.text(label, MenuTheme.textMuted()).font(MenuTheme.FONT_SMALL).height(30);
    }

    public static VantaUiNode settingRow(Font font, String title, String description,
                                         VantaUiNode control, int controlWidth, int descriptionWidth) {
        boolean hasDescription = description != null && !description.isBlank();
        VantaUiNode row = VantaUiNode.row(16, 16).height(hasDescription ? 64 : 56)
                .background(MenuTheme.row()).border(MenuTheme.borderRest()).radius(12)
                .align(VantaUiNode.Alignment.CENTER);
        VantaUiNode labels = VantaUiNode.column(2, 0).flex(1);
        labels.add(VantaUiNode.text(MenuTheme.fit(font, title, Math.max(40, descriptionWidth), MenuTheme.FONT_MEDIUM),
                MenuTheme.ink()).font(MenuTheme.FONT_MEDIUM).height(18));
        if (hasDescription) {
            labels.add(VantaUiNode.text(MenuTheme.fit(font, description, Math.max(40, descriptionWidth),
                    MenuTheme.FONT_SMALL), MenuTheme.textMuted()).font(MenuTheme.FONT_SMALL).height(16));
        }
        row.add(labels);
        row.add(control.width(controlWidth));
        return row;
    }

    // ---- cards -------------------------------------------------------------------------------

    public static Icon iconFor(ModEntry.Group group) {
        return switch (group) {
            case PERFORMANCE -> Icon.GAUGE;
            case HUD -> Icon.HUD;
            case UTILITY -> Icon.WRENCH;
            case QUALITY_OF_LIFE -> Icon.SPARKLE;
            case OTHER -> Icon.MODS;
        };
    }

    /** Categories share one neutral tone; the accent is reserved for state and selection. */
    static int groupTint(ModEntry.Group group) {
        return MenuTheme.light() ? 0xFF59627A : 0xFFA5A39D;
    }

    /** Draws a mod's artwork (jar icon, or a tinted tile with the group icon / initial) centred in a square. */
    public static void drawModArt(GuiGraphicsExtractor g, Font font, ModEntry entry, ModCatalog.IconTexture texture,
                                  int x, int y, int size) {
        boolean lit = entry.isBuiltIn() && entry.feature().isEnabled();
        int hue = entry.isBuiltIn() ? MenuTheme.hue(entry.group()) : MenuTheme.accent();
        if (lit) {
            name.vantaclient.client.gui.nvg.Vg.glow(g, x, y + size / 12, size, size - size / 12, size / 4.0f, size * 0.55f,
                    MenuTheme.alpha(hue, 150));
        }
        // Installed mods bring their own artwork; built-ins are a glyph on a live tile.
        if (!entry.isBuiltIn() && texture != null) {
            drawTexture(g, texture, x, y, size);
            return;
        }
        int tile = Math.max(6, size / 4);
        if (lit) {
            MenuTheme.gradient(g, x, y, size, size, tile, MenuTheme.mix(hue, 0xFFFFFFFF, 0.14f),
                    MenuTheme.mix(hue, 0xFF000000, 0.34f));
            name.vantaclient.client.gui.nvg.Vg.light(g, x, y, size, size, tile, x + size * 0.3f, y, size, 0,
                    0x55FFFFFF);
        } else {
            // The glyph is white, so the light theme needs a solid enough tile behind it.
            boolean day = MenuTheme.light();
            MenuTheme.gradient(g, x, y, size, size, tile, MenuTheme.alpha(hue, day ? 190 : 58),
                    MenuTheme.alpha(hue, day ? 150 : 20));
        }
        name.vantaclient.client.gui.nvg.Vg.light(g, x, y, size, size, tile, x + size / 2.0f, y, size, 1.0f,
                MenuTheme.alpha(lit ? 0xFFFFFFFF : hue, 190));
        if (entry.isBuiltIn() && texture != null) {
            drawTexture(g, texture, x, y, size);
        } else if (entry.isBuiltIn()) {
            int iconSize = size / 2;
            MenuIcons.draw(g, iconFor(entry.group()), x + (size - iconSize) / 2, y + (size - iconSize) / 2,
                    iconSize, lit || MenuTheme.light() ? 0xFFFFFFFF : MenuTheme.lift(hue, 0.15f));
        } else {
            String initial = entry.name().isBlank() ? "?" : entry.name().substring(0, 1).toUpperCase();
            MenuTheme.textCentered(g, font, initial, x + size / 2, y + size / 2, MenuTheme.ink(), MenuTheme.FONT_HEADING);
        }
    }

    private static void drawTexture(GuiGraphicsExtractor g, ModCatalog.IconTexture texture, int x, int y, int size) {
        int drawW = size;
        int drawH = size;
        if (texture.width() > texture.height()) drawH = Math.max(1, size * texture.height() / texture.width());
        else if (texture.height() > texture.width()) drawW = Math.max(1, size * texture.width() / texture.height());
        int left = x + (size - drawW) / 2;
        int top = y + (size - drawH) / 2;
        if (texture.png() != null && name.vantaclient.client.gui.nvg.Vg.surface()) {
            name.vantaclient.client.gui.nvg.Vg.imagePng(g, texture.id().toString(), texture.png(), left, top, drawW, drawH);
            return;
        }
        g.blit(RenderPipelines.GUI_TEXTURED, texture.id(), left, top, 0.0f, 0.0f, drawW, drawH,
                texture.width(), texture.height(), texture.width(), texture.height());
    }

    private static final int SWITCH_W = 34;
    private static final int SWITCH_H = 18;

    private static final float INTRO_STEP_MS = 28;
    private static final float INTRO_MS = 260;
    private static final float BURST_MS = 520;
    private static long introStart;

    /** Makes the next mod tiles rise into place, one after another. */
    public static void replayIntro() {
        introStart = System.nanoTime();
    }

    /** Eased 0..1 arrival of the tile at {@code index}; 0 means its turn has not come yet. */
    private static float arrival(int index) {
        if (!name.vantaclient.client.config.VantaClientPreferences.get().animations) return 1.0f;
        float elapsed = (System.nanoTime() - introStart) / 1_000_000.0f - Math.min(index, 11) * INTRO_STEP_MS;
        if (elapsed >= INTRO_MS) return 1.0f;
        float left = 1.0f - Math.max(0.0f, elapsed / INTRO_MS);
        return 1.0f - left * left * left;
    }

    /** Eases a tile's switch toward its feature state; lives as long as the tile that owns it. */
    private static final class SwitchMotion {
        private float value = -1;
        private long last;
        private long switchedOn;
        private boolean wasOn;

        /** 0..1 through the flash that follows turning on, or -1 when there is none. */
        float burst() {
            if (switchedOn == 0 || !name.vantaclient.client.config.VantaClientPreferences.get().animations) return -1;
            float t = (System.nanoTime() - switchedOn) / 1_000_000.0f / BURST_MS;
            return t < 1.0f ? t : -1;
        }

        float advance(boolean on) {
            long now = System.nanoTime();
            if (on && !wasOn && value >= 0) switchedOn = now;
            wasOn = on;
            float target = on ? 1.0f : 0.0f;
            value = value < 0 ? target : name.vantaclient.client.gui.framework.VantaUiMotion.approach(value, target,
                    18.0f, name.vantaclient.client.gui.framework.VantaUiMotion.frameDeltaSeconds(last, now),
                    name.vantaclient.client.config.VantaClientPreferences.get().animations);
            last = now;
            return value;
        }
    }

    private static void tileSwitch(GuiGraphicsExtractor g, int x, int y, float t, boolean hot, int color) {
        if (t > 0.01f) {
            name.vantaclient.client.gui.nvg.Vg.glow(g, x, y, SWITCH_W, SWITCH_H, SWITCH_H / 2.0f, 10,
                    MenuTheme.alpha(color, Math.round(150 * t)));
        }
        int off = MenuTheme.t(hot ? 0xFF4A4C52 : 0xFF35373C);
        MenuTheme.fill(g, x, y, SWITCH_W, SWITCH_H, SWITCH_H / 2, MenuTheme.mix(off, color, t));
        if (hot) MenuTheme.outline(g, x, y, SWITCH_W, SWITCH_H, SWITCH_H / 2, 0x99FFFFFF);
        int knob = SWITCH_H - 4;
        MenuTheme.fill(g, x + 2 + Math.round((SWITCH_W - 4 - knob) * t), y + 2, knob, knob, knob / 2, 0xFFFFFFFF);
    }

    /** Same effect as the switch on the mod's own page: flip it and persist the choice. */
    private static void flip(ModEntry entry) {
        entry.feature().toggle();
        entry.feature().saveConfig();
        DropperUtilsConfig.save();
    }

    /** What a tile says on hover: what the mod does, falling back to where its settings live. */
    private static String tileHint(ModEntry entry) {
        if (!entry.description().isBlank()) return entry.description();
        if (entry.configurableInVanta()) return "Settings available in Vanta";
        return entry.hasOwnConfigScreen() ? "Opens the mod's own settings" : "No settings Vanta can edit";
    }

    public static VantaUiNode modCard(ModEntry entry, Supplier<ModCatalog.IconTexture> icon,
                                      Supplier<Boolean> favorite, Runnable open, int index) {
        SwitchMotion motion = new SwitchMotion();
        VantaUiNode card = VantaUiNode.canvas((g, font, x, y, w, h, st) -> {
            int accent = MenuTheme.accent();
            float hover = st.hover();
            int hue = entry.isBuiltIn() ? MenuTheme.hue(entry.group()) : accent;
            boolean lit = entry.isBuiltIn() && entry.feature().isEnabled();
            float arrived = arrival(index);
            if (arrived <= 0.0f) return;
            float on = entry.isBuiltIn() ? motion.advance(lit) : 0.0f;
            float burst = motion.burst();
            y += Math.round((1.0f - arrived) * 22) - Math.round(3 * hover);
            if (hover > 0.01f) {
                name.vantaclient.client.gui.nvg.Vg.glow(g, x, y + 8, w, h - 8, 16, 20,
                        MenuTheme.alpha(0xFF000000, Math.round(130 * hover)));
            }
            if (on > 0.01f || hover > 0.01f) {
                name.vantaclient.client.gui.nvg.Vg.glow(g, x, y, w, h, 16, 14,
                        MenuTheme.alpha(hue, Math.round(62 * on + 40 * hover)));
            }
            MenuTheme.gradient(g, x, y, w, h, 16,
                    MenuTheme.mix(MenuTheme.t(0x8C202226), MenuTheme.t(0xB42A2C31), hover),
                    MenuTheme.mix(MenuTheme.t(0x8C141517), MenuTheme.t(0xB41A1B1E), hover));
            if (lit) {
                // Light rising from the powered tile.
                name.vantaclient.client.gui.nvg.Vg.light(g, x, y, w, h, 16, x + w / 2.0f, y + 52, w * 0.75f, 0,
                        MenuTheme.alpha(hue, 44));
            }
            if (burst >= 0) {
                // A ring of light runs out from the tile as it powers up.
                float fade = 1.0f - burst;
                name.vantaclient.client.gui.nvg.Vg.light(g, x, y, w, h, 16, x + w / 2.0f, y + 52,
                        20 + w * 1.3f * burst, 0, MenuTheme.alpha(hue, Math.round(150 * fade)));
                int spread = Math.round(9 * burst);
                MenuTheme.outline(g, x - spread, y - spread, w + spread * 2, h + spread * 2, 16 + spread,
                        MenuTheme.alpha(hue, Math.round(230 * fade)));
            }
            MenuTheme.outline(g, x, y, w, h, 16, lit ? MenuTheme.alpha(hue, 120) : MenuTheme.t(0x1AFFFFFF));
            MenuTheme.cursorLight(g, x, y, w, h, 16, st.mouseX(), st.mouseY(), hue);
            if (Boolean.TRUE.equals(favorite.get())) {
                MenuIcons.draw(g, Icon.STAR_FILLED, x + w - 28, y + 12, 16, MenuTheme.t(0xFFF2C14E));
            }
            if (entry.isBuiltIn()) {
                boolean hot = st.hovered() && st.mouseX() < x + 56 && st.mouseY() < y + 42;
                tileSwitch(g, x + 12, y + 12, on, hot, hue);
            }
            int art = 60;
            int pop = burst >= 0 ? Math.round((float) Math.sin(Math.PI * Math.min(1.0f, burst * 1.6f)) * 8) : 0;
            if (entry.isBuiltIn() && LiveArt.supports(entry.feature())) {
                LiveArt.draw(g, entry.feature(), x + 10, y + 34, w - 20, 60, hue);
                if (!lit) MenuTheme.fill(g, x + 10, y + 34, w - 20, 60, 10, 0x55090A0C);
            } else {
                drawModArt(g, font, entry, icon.get(), x + (w - art - pop) / 2,
                        y + 22 - Math.round(2 * hover) - pop / 2, art + Math.max(0, pop));
            }
            String name = MenuTheme.fit(font, entry.name(), w - 28, MenuTheme.FONT_MEDIUM);
            MenuTheme.textCentered(g, font, name, x + w / 2, y + 22 + art + 24, MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
            if (!entry.configurableInVanta()) {
                String status = entry.hasOwnConfigScreen() ? "Own settings" : "No options";
                int chipW = MenuTheme.width(font, status, MenuTheme.FONT_SMALL) + 22;
                int chipX = x + (w - chipW) / 2;
                int chipY = y + h - 14 - 22;
                MenuTheme.fill(g, chipX, chipY, chipW, 22, 11, MenuTheme.t(0x1FFFFFFF));
                MenuTheme.textCentered(g, font, status, x + w / 2, chipY + 11, MenuTheme.textDim(), MenuTheme.FONT_SMALL);
            } else {
                // Coloured category pill, like the name pills on OneConfig's mod grid.
                int tint = entry.isBuiltIn() ? hue : groupTint(entry.group());
                String label = entry.isBuiltIn() ? entry.group().label()
                        : entry.hasOwnConfigScreen() ? "Mod" : "Integration";
                int pillW = MenuTheme.width(font, label, MenuTheme.FONT_SMALL) + 24;
                int pillX = x + (w - pillW) / 2;
                int pillY = y + h - 14 - 22;
                MenuTheme.fill(g, pillX, pillY, pillW, 22, 11, MenuTheme.alpha(tint, Math.round(28 + 34 * hover)));
                MenuTheme.outline(g, pillX, pillY, pillW, 22, 11, MenuTheme.alpha(tint, Math.round(70 + 90 * hover)));
                MenuTheme.textCentered(g, font, label, x + w / 2, pillY + 11,
                        MenuTheme.lift(tint, 0.55f), MenuTheme.FONT_SMALL);
            }
            focusRing(g, st, x, y, w, h, 16);
        }).height(150).tooltip(tileHint(entry)).onClick(open);
        if (entry.isBuiltIn()) {
            card.onClickAt((localX, localY, width, height) -> {
                if (localX < 56 && localY < 42) flip(entry);
                else open.run();
            });
        }
        return card;
    }

    public static VantaUiNode modRow(ModEntry entry, Supplier<ModCatalog.IconTexture> icon,
                                     Supplier<Boolean> favorite, Runnable open, int index) {
        SwitchMotion motion = new SwitchMotion();
        VantaUiNode row = VantaUiNode.canvas((g, font, x, y, w, h, st) -> {
            float arrived = arrival(index);
            if (arrived <= 0.0f) return;
            x += Math.round((1.0f - arrived) * 30);
            int accent = MenuTheme.accent();
            MenuTheme.fill(g, x, y, w, h, 14, MenuTheme.mix(MenuTheme.t(0x8C191A1C), MenuTheme.t(0xB4222325), st.hover()));
            MenuTheme.outline(g, x, y, w, h, 14, MenuTheme.t(0x1CFFFFFF));
            MenuTheme.cursorLight(g, x, y, w, h, 14, st.mouseX(), st.mouseY(),
                    entry.isBuiltIn() ? MenuTheme.hue(entry.group()) : accent);
            drawModArt(g, font, entry, icon.get(), x + 12, y + (h - 36) / 2, 36);
            int nameX = x + 62;
            MenuTheme.text(g, font, MenuTheme.fit(font, entry.name(), w - 300, MenuTheme.FONT_MEDIUM),
                    nameX, y + h / 2 - 8, MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
            String detail = entry.isBuiltIn() ? entry.group().label()
                    : entry.version().isBlank() ? "Installed mod" : "Installed mod · " + entry.version();
            MenuTheme.text(g, font, MenuTheme.fit(font, detail, w - 300, MenuTheme.FONT_SMALL),
                    nameX, y + h / 2 + 9, MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
            if (Boolean.TRUE.equals(favorite.get())) {
                MenuIcons.draw(g, Icon.STAR_FILLED, x + w - 214, y + (h - 16) / 2, 16, MenuTheme.t(0xFFF2C14E));
            }
            if (entry.isBuiltIn()) {
                boolean hot = st.hovered() && st.mouseX() >= x + w - 186 && st.mouseX() < x + w - 132;
                tileSwitch(g, x + w - 176, y + (h - SWITCH_H) / 2, motion.advance(entry.feature().isEnabled()),
                        hot, MenuTheme.hue(entry.group()));
            } else {
                MenuTheme.dot(g, x + w - 150, y + h / 2, 8,
                        entry.configurableInVanta() ? accent : MenuTheme.neutralDot());
            }
            int bw = 112;
            int bh = 34;
            int bx = x + w - bw - 14;
            int by = y + (h - bh) / 2;
            MenuTheme.accentFill(g, bx, by, bw, bh, 11, st.hover());
            MenuTheme.textCentered(g, font, entry.configurableInVanta() ? "Configure" : "Open",
                    bx + bw / 2, by + bh / 2, 0xFFFFFFFF, MenuTheme.FONT_MEDIUM);
            focusRing(g, st, x, y, w, h, 12);
        }).height(60).tooltip(tileHint(entry)).onClick(open);
        if (entry.isBuiltIn()) {
            row.onClickAt((localX, localY, width, height) -> {
                if (localX >= width - 186 && localX < width - 132) flip(entry);
                else open.run();
            });
        }
        return row;
    }
}
