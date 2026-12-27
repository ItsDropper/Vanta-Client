package name.vantaclient.client.hudpack;

import name.vantaclient.api.hud.VantaHudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

/** The three rows of the inventory above the hotbar, visible without opening it. */
final class InventoryHud implements VantaHudElement {
    private static final int COLUMNS = 9;
    private static final int ROWS = 3;
    private static final int CELL = 18;

    @Override public String id() { return "inventory"; }

    @Override public String displayName() { return "Inventory"; }

    @Override public int getWidth() { return COLUMNS * CELL; }

    @Override public int getHeight() { return ROWS * CELL; }

    @Override public void render(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        for (int slot = 0; slot < COLUMNS * ROWS; slot++) {
            int x = slot % COLUMNS * CELL + 1;
            int y = slot / COLUMNS * CELL + 1;
            name.vantaclient.client.hud.HudPaint.fill(graphics, x, y, 16, 16, 3.0f, 0x33F6F4EE);
            if (player == null) continue;
            // Slots 0-8 are the hotbar, which is already on screen.
            ItemStack stack = player.getInventory().getItem(slot + COLUMNS);
            if (stack.isEmpty()) continue;
            graphics.item(stack, x, y);
            graphics.itemDecorations(client.font, stack, x, y);
        }
    }

    @Override public float initialX() { return 0.04f; }

    @Override public float initialY() { return 0.60f; }
}
