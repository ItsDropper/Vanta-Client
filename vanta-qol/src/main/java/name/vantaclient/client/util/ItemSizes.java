package name.vantaclient.client.util;

import name.vantaclient.client.config.DropperUtilsConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The size each item is drawn at in the first-person hand, in percent of the game's own size. */
public final class ItemSizes {
    public static final int MIN = 10;
    public static final int MAX = 150;

    private ItemSizes() {}

    public static String idOf(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    public static int percentFor(ItemStack stack) {
        return percentFor(idOf(stack.getItem()));
    }

    public static int percentFor(String id) {
        DropperUtilsConfig config = DropperUtilsConfig.get();
        Integer own = config.itemSizeUniform || config.itemSizes == null ? null : config.itemSizes.get(id);
        return clamp(own == null ? config.itemScale : own);
    }

    public static int clamp(int percent) {
        return Math.max(MIN, Math.min(MAX, percent));
    }
}
