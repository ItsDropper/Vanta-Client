package name.vantaclient.client.render;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.CrosshairFeature;
import name.vantaclient.client.util.CrosshairShape;
import name.vantaclient.client.util.Palette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.HitResult;

/** Draws the user's crosshair in screen pixels, so it stays sharp at every GUI scale. */
public final class CustomCrosshair {
    private CustomCrosshair() {}

    /** Returns false to leave Minecraft's own crosshair in place. */
    public static boolean render(GuiGraphicsExtractor g) {
        Minecraft client = Minecraft.getInstance();
        if (!CrosshairFeature.INSTANCE.isEnabled() || client.player == null
                || !client.options.getCameraType().isFirstPerson() || client.player.isSpectator()
                || client.gui.hud.getDebugOverlay().showDebugScreen()) {
            return false;
        }
        DropperUtilsConfig config = DropperUtilsConfig.get();
        String pixels = CrosshairShape.sanitize(config.crosshairPixels);
        int color = Palette.rgb(config.crosshairColor);
        if (config.crosshairTargetColor && client.hitResult != null
                && client.hitResult.getType() == HitResult.Type.ENTITY) {
            color = Palette.rgb("Red");
        }
        float guiScale = (float) client.getWindow().getGuiScale();
        int cell = Math.max(1, Math.round(config.crosshairSize / 100.0f * Math.max(1.0f, guiScale)));
        int extent = CrosshairShape.SIZE * cell;
        int left = (client.getWindow().getWidth() - extent) / 2;
        int top = (client.getWindow().getHeight() - extent) / 2;

        g.pose().pushMatrix();
        g.pose().scale(1.0f / guiScale);
        if (config.crosshairOutline) {
            cells(g, pixels, left, top, cell, 1, Palette.withAlpha(Palette.rgb("Black"), 190));
        }
        cells(g, pixels, left, top, cell, 0, color);
        // The attack cooldown, which the replaced crosshair would otherwise have shown.
        float charge = client.player.getAttackStrengthScale(0.0f);
        if (charge < 1.0f) {
            int width = extent * 2 / 3;
            int x = left + (extent - width) / 2;
            int y = top + extent + cell;
            g.fill(x, y, x + width, y + cell, 0x80000000);
            g.fill(x, y, x + Math.round(width * charge), y + cell, color);
        }
        g.pose().popMatrix();
        return true;
    }

    private static void cells(GuiGraphicsExtractor g, String pixels, int left, int top, int cell, int grow, int color) {
        for (int index = 0; index < pixels.length(); index++) {
            if (pixels.charAt(index) != '1') continue;
            int x = left + index % CrosshairShape.SIZE * cell;
            int y = top + index / CrosshairShape.SIZE * cell;
            g.fill(x - grow, y - grow, x + cell + grow, y + cell + grow, color);
        }
    }
}
