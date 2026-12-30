package name.vantaclient.client.util;

import com.mojang.blaze3d.platform.NativeImage;
import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.HitColorFeature;
import name.vantaclient.mixin.OverlayTextureAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;

import java.util.List;

/** Repaints the hurt rows of the game's entity overlay texture. */
public final class HitTint {
    public static final List<String> NAMES =
            List.of("Red", "Orange", "Yellow", "Green", "Aqua", "Blue", "Purple", "White");
    private static final int[] COLORS =
            {0xFF0000, 0xFF8000, 0xFFE000, 0x20E040, 0x20E0FF, 0x2060FF, 0xA030FF, 0xFFFFFF};
    /** The game's own hurt pixel. The alpha is how much of the original color stays. */
    private static final int VANILLA = 0xB2FF0000;

    private static int applied = VANILLA;

    private HitTint() {}

    public static int rgb(String name) {
        return 0xFF000000 | COLORS[Math.max(0, NAMES.indexOf(name))];
    }

    static int argb(String name, int strength) {
        int index = Math.max(0, NAMES.indexOf(name));
        int keep = Math.round(255 * (1.0f - Math.max(0, Math.min(100, strength)) / 100.0f));
        return keep << 24 | COLORS[index];
    }

    public static void tick(Minecraft client) {
        DropperUtilsConfig config = DropperUtilsConfig.get();
        int wanted = HitColorFeature.INSTANCE.isEnabled()
                ? argb(config.hitColorName, config.hitColorStrength) : VANILLA;
        if (wanted == applied || client.gameRenderer == null) return;
        DynamicTexture texture = ((OverlayTextureAccessor) client.gameRenderer.overlayTexture()).vanta$texture();
        NativeImage pixels = texture.getPixels();
        if (pixels == null) return;
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 16; x++) pixels.setPixel(x, y, wanted);
        }
        texture.upload();
        applied = wanted;
    }
}
