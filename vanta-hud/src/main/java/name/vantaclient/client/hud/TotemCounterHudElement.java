package name.vantaclient.client.hud;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.TotemCounterFeature;
import name.vantaclient.client.hudeditor.HudElement;
import name.vantaclient.client.feature.PerformanceOptimizerFeature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class TotemCounterHudElement extends HudElement {
    private static ItemStack totemIcon;

    private static ItemStack totemIcon() {
        if (totemIcon == null) {
            totemIcon = new ItemStack(Items.TOTEM_OF_UNDYING);
        }
        return totemIcon;
    }

    private int cachedInventoryTotems;
    private long lastInventoryTick = Long.MIN_VALUE;
    private Object cachedWorld;
    private Object cachedPlayer;
    private int lastDisplayedCount = Integer.MIN_VALUE;
    private String cachedCountText = "0";

    public TotemCounterHudElement() {
        super(DropperUtilsConfig.get().totemHudX, DropperUtilsConfig.get().totemHudY);
        scale = DropperUtilsConfig.get().totemCounterScale;
    }

    @Override public net.minecraft.world.item.ItemStack getLibraryIcon() { return new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TOTEM_OF_UNDYING); }

    @Override public boolean isPlaced() { return TotemCounterFeature.INSTANCE.isEnabled(); }

    @Override public void setPlaced(boolean placed) {
        TotemCounterFeature.INSTANCE.setEnabled(placed);
        TotemCounterFeature.INSTANCE.saveConfig();
        name.vantaclient.client.config.DropperUtilsConfig.save();
    }

    @Override
    public boolean shouldRender() {
        return isPlaced();
    }

    @Override
    protected void renderElement(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        graphics.item(totemIcon(), 0, 0);
        HudText.draw(graphics, getCountText(mc), 20, 5, 0xFF00FF00);
    }

    private int getCount(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            cachedInventoryTotems = 0;
            lastInventoryTick = Long.MIN_VALUE;
            cachedWorld = null;
            cachedPlayer = null;
            return 0;
        }
        if (PerformanceOptimizerFeature.INSTANCE.isEnabled()) {
            return HudPerformanceCache.getTotemCount();
        }

        long gameTime = mc.level.getGameTime();
        if (shouldRefreshInventoryCount(lastInventoryTick, gameTime,
                cachedWorld, mc.level, cachedPlayer, mc.player)) {
            cachedInventoryTotems = mc.player.getInventory().countItem(Items.TOTEM_OF_UNDYING);
            lastInventoryTick = gameTime;
            cachedWorld = mc.level;
            cachedPlayer = mc.player;
        }
        return cachedInventoryTotems;
    }

    private String getCountText(Minecraft mc) {
        int count = getCount(mc);
        if (count != lastDisplayedCount) {
            lastDisplayedCount = count;
            cachedCountText = Integer.toString(count);
        }
        return cachedCountText;
    }

    public static boolean shouldRefreshInventoryCount(long lastGameTime, long currentGameTime,
                                                       Object previousWorld, Object currentWorld,
                                                       Object previousPlayer, Object currentPlayer) {
        return lastGameTime != currentGameTime
                || previousWorld != currentWorld
                || previousPlayer != currentPlayer;
    }

    @Override
    public int getWidth() {
        Minecraft mc = Minecraft.getInstance();
        return Math.max(16, 20 + HudText.width(getCountText(mc)));
    }

    @Override
    public int getHeight() {
        return Math.max(16, 5 + Minecraft.getInstance().font.lineHeight);
    }

    @Override
    public void savePosition() {
        DropperUtilsConfig.get().totemHudX = xPercent;
        DropperUtilsConfig.get().totemHudY = yPercent;
        DropperUtilsConfig.save();
    }

    @Override
    public void setScale(float value) {
        super.setScale(value);
        DropperUtilsConfig.get().totemCounterScale = scale;
        DropperUtilsConfig.save();
    }

    public float getScale() { return scale; }
}
