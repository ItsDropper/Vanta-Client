package name.vantaclient.client.gui.nvg;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

/**
 * Renderer-independent NanoVG compatibility surface. All drawing is submitted through
 * GuiGraphicsExtractor, so Minecraft owns the active graphics backend (OpenGL, Vulkan, or another backend).
 */
final class NanoVgGuiFallback {
    private NanoVgGuiFallback() {}

    static float unit() {
        return Minecraft.getInstance().getWindow().getGuiScaledHeight() / 720.0f;
    }

    static int viewWidth(float unit) {
        return Math.round(Minecraft.getInstance().getWindow().getGuiScaledWidth() / unit);
    }

    static int viewHeight(float unit) {
        return Math.round(Minecraft.getInstance().getWindow().getGuiScaledHeight() / unit);
    }

    static void roundRect(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int color, float unit) {
        roundedGradient(g, x, y, w, h, radius, color, color, unit);
    }

    static void gradientRoundRect(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius,
                                  int top, int bottom, float unit) {
        roundedGradient(g, x, y, w, h, radius, top, bottom, unit);
    }

    private static void roundedGradient(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius,
                                         int top, int bottom, float unit) {
        int left = Math.round(x * unit), topY = Math.round(y * unit);
        int width = Math.max(0, Math.round(w * unit)), height = Math.max(0, Math.round(h * unit));
        if (width == 0 || height == 0) return;
        int r = Math.max(0, Math.min(Math.round(radius * unit), Math.min(width, height) / 2));
        for (int row = 0; row < height; row++) {
            float dy = row < r ? r - row - 0.5f : row >= height - r ? row - (height - r) + 0.5f : 0;
            int inset = dy == 0 ? 0 : Math.max(0, (int) Math.ceil(r - Math.sqrt(Math.max(0, r * r - dy * dy))));
            int color = blend(top, bottom, height <= 1 ? 0 : row / (float) (height - 1));
            if ((color >>> 24) != 0 && width > inset * 2) {
                g.fill(left + inset, topY + row, left + width - inset, topY + row + 1, color);
            }
        }
    }

    static void outline(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius,
                        float thickness, int color, float unit) {
        int left = Math.round(x * unit), top = Math.round(y * unit);
        int width = Math.max(0, Math.round(w * unit)), height = Math.max(0, Math.round(h * unit));
        int t = Math.max(1, Math.round(thickness * unit));
        if (width <= 0 || height <= 0) return;
        int r = Math.max(0, Math.min(Math.round(radius * unit), Math.min(width, height) / 2));
        for (int row = 0; row < height; row++) {
            float dy = row < r ? r - row - 0.5f : row >= height - r ? row - (height - r) + 0.5f : 0;
            int outerInset = dy == 0 ? 0 : Math.max(0, (int) Math.ceil(r - Math.sqrt(Math.max(0, r * r - dy * dy))));
            int innerWidth = width - t * 2, innerHeight = height - t * 2;
            if (innerWidth <= 0 || row < t || row >= height - t) {
                g.fill(left + outerInset, top + row, left + width - outerInset, top + row + 1, color);
                continue;
            }
            int innerR = Math.max(0, r - t);
            int innerRow = row - t;
            float innerDy = innerRow < innerR ? innerR - innerRow - 0.5f
                    : innerRow >= innerHeight - innerR ? innerRow - (innerHeight - innerR) + 0.5f : 0;
            int innerInset = innerDy == 0 ? 0 : Math.max(0,
                    (int) Math.ceil(innerR - Math.sqrt(Math.max(0, innerR * innerR - innerDy * innerDy))));
            int innerLeft = left + t + innerInset;
            int innerRight = left + width - t - innerInset;
            if (innerLeft > left + outerInset) g.fill(left + outerInset, top + row, innerLeft, top + row + 1, color);
            if (left + width - outerInset > innerRight) {
                g.fill(innerRight, top + row, left + width - outerInset, top + row + 1, color);
            }
        }
    }

    static void shadow(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius,
                       float blur, int color, float unit) {
        int layers = Math.max(2, Math.min(10, Math.round(blur * unit / 2.0f)));
        for (int i = layers; i >= 1; i--) {
            float spread = blur * i / layers;
            int alpha = Math.round(((color >>> 24) & 255) * (1.0f - i / (float) (layers + 1)) * 0.30f);
            int shade = (alpha << 24) | (color & 0x00FFFFFF);
            roundRect(g, x - spread, y + 2 + spread * 0.35f,
                    w + spread * 2, h + spread * 1.3f, radius + spread * 0.5f, shade, unit);
        }
    }

    static void disc(GuiGraphicsExtractor g, float cx, float cy, float radius, int color, float unit) {
        int r = Math.max(0, Math.round(radius * unit));
        int centerX = Math.round(cx * unit), centerY = Math.round(cy * unit);
        for (int row = -r; row <= r; row++) {
            int half = (int) Math.floor(Math.sqrt(Math.max(0, r * r - row * row)));
            g.fill(centerX - half, centerY + row, centerX + half + 1, centerY + row + 1, color);
        }
    }

    static void text(GuiGraphicsExtractor g, String value, float x, float centerY, float size,
                     String font, int color, float unit, boolean centered) {
        String fontName = switch (font) {
            case NanoVgContext.MEDIUM -> "medium";
            case NanoVgContext.BOLD -> "bold";
            default -> "ui";
        };
        var fontId = Identifier.fromNamespaceAndPath("vanta", fontName);
        Component component = Component.literal(value)
                .withStyle(style -> style.withFont(new FontDescription.Resource(fontId)));
        var minecraftFont = Minecraft.getInstance().font;
        float scale = Math.max(0.01f, size * unit / 9.0f);
        float drawX = x * unit;
        if (centered) drawX -= minecraftFont.width(component) * scale / 2.0f;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(drawX, centerY * unit - minecraftFont.lineHeight * scale / 2.0f);
        pose.scale(scale, scale);
        g.text(minecraftFont, component, 0, 0, color, false);
        pose.popMatrix();
    }

    private static int blend(int from, int to, float t) {
        t = Math.max(0.0f, Math.min(1.0f, t));
        int a = Math.round(((from >>> 24) & 255) * (1 - t) + ((to >>> 24) & 255) * t);
        int r = Math.round(((from >>> 16) & 255) * (1 - t) + ((to >>> 16) & 255) * t);
        int green = Math.round(((from >>> 8) & 255) * (1 - t) + ((to >>> 8) & 255) * t);
        int b = Math.round((from & 255) * (1 - t) + (to & 255) * t);
        return (a << 24) | (r << 16) | (green << 8) | b;
    }
}
