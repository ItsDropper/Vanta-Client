package name.vantaclient.client.gui;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.ItemSizeFeature;
import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.gui.nvg.Vg;
import name.vantaclient.client.util.ItemSizes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** A searchable gallery of every item, each with its own first-person size. */
public final class ItemSizeScreen extends VantaToolScreen {
    private static final int COLUMNS = 9;
    private static final int ROWS = 6;
    private static final int TILE = 60;
    private static final int STEP = 64;
    private static final int GRID_X = 18;
    private static final int GRID_Y = 118;
    private static final int SIDE_X = 618;
    private static final int SIDE_W = 264;
    private static final int ICON = 32;

    private record Entry(Item item, String id, String name, String searchable) {}

    private record Icon(ItemStack stack, int x, int y, int size, int background) {}

    private final List<Entry> all = new ArrayList<>();
    private final List<Entry> shown = new ArrayList<>();
    private final List<Icon> icons = new ArrayList<>();
    private String query = "";
    private boolean changedOnly;
    private int firstRow;
    private Entry selected;

    public ItemSizeScreen(Screen parent) {
        super(parent, "Item sizes");
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            String id = ItemSizes.idOf(item);
            String name = Component.translatable(item.getDescriptionId()).getString();
            all.add(new Entry(item, id, name, (name + " " + id).toLowerCase(Locale.ROOT)));
        }
        all.sort(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
        filter();
    }

    private void filter() {
        String wanted = query.toLowerCase(Locale.ROOT).trim();
        DropperUtilsConfig config = DropperUtilsConfig.get();
        shown.clear();
        for (Entry entry : all) {
            if (changedOnly && !config.itemSizes.containsKey(entry.id())) continue;
            if (wanted.isEmpty() || entry.searchable().contains(wanted)) shown.add(entry);
        }
        firstRow = 0;
    }

    private int lastRow() {
        return Math.max(0, (shown.size() + COLUMNS - 1) / COLUMNS - ROWS);
    }

    @Override
    protected void drawWindow(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        DropperUtilsConfig config = DropperUtilsConfig.get();
        icons.clear();
        title(g, "Item sizes", "Pick an item, then drag its size. 100% is how the game draws it.", mouseX, mouseY);

        MenuTheme.fill(g, GRID_X, 68, 420, 38, 12, MenuTheme.field());
        MenuTheme.text(g, font, query.isEmpty() ? "Type to search items" : query + "_", GRID_X + 14, 87,
                query.isEmpty() ? MenuTheme.textDim() : MenuTheme.ink(), MenuTheme.FONT_UI);
        button(g, GRID_X + 430, 68, 142, 38, changedOnly ? "Show all items" : "Only changed", changedOnly,
                mouseX, mouseY, () -> {
                    changedOnly = !changedOnly;
                    filter();
                });

        firstRow = Math.max(0, Math.min(firstRow, lastRow()));
        int tileColor = MenuTheme.mix(MenuTheme.panel(), 0xFFFFFFFF, 0.05f) | 0xFF000000;
        String hovered = null;
        for (int slot = 0; slot < COLUMNS * ROWS; slot++) {
            int index = firstRow * COLUMNS + slot;
            if (index >= shown.size()) break;
            Entry entry = shown.get(index);
            int x = GRID_X + slot % COLUMNS * STEP;
            int y = GRID_Y + slot / COLUMNS * STEP;
            boolean hover = mouseX >= x && mouseY >= y && mouseX < x + TILE && mouseY < y + TILE;
            if (hover) hovered = entry.name();
            MenuTheme.fill(g, x, y, TILE, TILE, 10, tileColor);
            if (entry == selected) MenuTheme.outline(g, x, y, TILE, TILE, 10, MenuTheme.accent());
            else if (hover) MenuTheme.outline(g, x, y, TILE, TILE, 10, MenuTheme.alpha(MenuTheme.wash(), 110));
            icon(g, entry, x + (TILE - ICON) / 2, y + 8, ICON, tileColor);
            Integer own = config.itemSizes.get(entry.id());
            if (own != null && !config.itemSizeUniform) {
                String badge = own + "%";
                int w = MenuTheme.width(font, badge, MenuTheme.FONT_SMALL);
                MenuTheme.text(g, font, badge, x + (TILE - w) / 2, y + TILE - 10,
                        MenuTheme.lift(MenuTheme.accent(), 0.45f), MenuTheme.FONT_SMALL);
            }
            clickable(x, y, TILE, TILE, () -> selected = entry);
        }
        String footer = hovered != null ? hovered
                : shown.isEmpty() ? "No items match."
                : shown.size() + " items. Scroll for more.";
        MenuTheme.text(g, font, footer, GRID_X, GRID_Y + ROWS * STEP + 20, MenuTheme.textDim(), MenuTheme.FONT_SMALL);

        side(g, config, tileColor, mouseX, mouseY);
    }

    private void side(GuiGraphicsExtractor g, DropperUtilsConfig config, int tileColor, int mouseX, int mouseY) {
        MenuTheme.fill(g, SIDE_X - 8, 68, SIDE_W + 16, HEIGHT - 86, 14, MenuTheme.alpha(MenuTheme.wash(), 14));
        if (!ItemSizeFeature.INSTANCE.isEnabled()) {
            button(g, SIDE_X, 78, SIDE_W, 34, "Turn on Item Size", true, mouseX, mouseY, () -> {
                ItemSizeFeature.INSTANCE.toggle();
                ItemSizeFeature.INSTANCE.saveConfig();
                DropperUtilsConfig.save();
            });
        }
        slider(g, SIDE_X, 120, SIDE_W, "All items", config.itemScale, ItemSizes.MIN, ItemSizes.MAX, "%",
                value -> config.itemScale = value);
        toggle(g, SIDE_X, 172, SIDE_W, "One size for every item", config.itemSizeUniform, () -> {
            config.itemSizeUniform = !config.itemSizeUniform;
            commit();
        });

        if (selected == null) {
            MenuTheme.text(g, font, "Pick an item to give it its own size.", SIDE_X, 240,
                    MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        } else {
            MenuTheme.fill(g, SIDE_X + SIDE_W / 2 - 52, 214, 104, 104, 14, tileColor);
            // The preview grows and shrinks with the size being chosen.
            int size = Math.max(10, Math.round(64 * ItemSizes.percentFor(selected.id()) / 100.0f));
            icon(g, selected, SIDE_X + SIDE_W / 2 - size / 2, 266 - size / 2, size, tileColor);
            String name = MenuTheme.fit(font, selected.name(), SIDE_W, MenuTheme.FONT_MEDIUM);
            MenuTheme.text(g, font, name, SIDE_X + (SIDE_W - MenuTheme.width(font, name, MenuTheme.FONT_MEDIUM)) / 2,
                    336, MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
            if (config.itemSizeUniform) {
                MenuTheme.text(g, font, "Turn off \"One size\" to change this item.", SIDE_X, 370,
                        MenuTheme.textDim(), MenuTheme.FONT_SMALL);
            } else {
                String id = selected.id();
                slider(g, SIDE_X, 352, SIDE_W, "This item", ItemSizes.percentFor(id), ItemSizes.MIN,
                        ItemSizes.MAX, "%", value -> config.itemSizes.put(id, value));
                button(g, SIDE_X, 404, SIDE_W, 32, "Use the size for all items", false, mouseX, mouseY, () -> {
                    config.itemSizes.remove(id);
                    commit();
                });
                String family = family(id);
                if (family != null) {
                    button(g, SIDE_X, 442, SIDE_W, 32, "Same size for every " + family, false, mouseX, mouseY,
                            () -> {
                                int chosen = ItemSizes.percentFor(id);
                                for (Entry entry : all) {
                                    if (family.equals(family(entry.id()))) config.itemSizes.put(entry.id(), chosen);
                                }
                                commit();
                            });
                }
            }
        }
        button(g, SIDE_X, HEIGHT - 60, SIDE_W, 32, "Clear all item sizes", false, mouseX, mouseY, () -> {
            config.itemSizes.clear();
            commit();
            filter();
        });
    }

    /** The kind of tool or gear an item is, such as "sword" for every sword, or null. */
    private static String family(String id) {
        for (String kind : new String[]{"sword", "pickaxe", "shovel", "hoe", "spear", "helmet", "chestplate",
                "leggings", "boots"}) {
            if (id.endsWith("_" + kind)) return kind;
        }
        if (id.endsWith("_axe")) return "axe";
        return null;
    }

    private void icon(GuiGraphicsExtractor g, Entry entry, int x, int y, int size, int background) {
        ItemStack stack = stackOf(entry.item());
        if (stack.isEmpty()) {
            // Item components are only known once a world has been joined on some versions.
            MenuTheme.text(g, font, entry.name().substring(0, Math.min(2, entry.name().length())),
                    x + size / 2 - 7, y + size / 2, MenuTheme.textDim(), MenuTheme.FONT_MEDIUM);
            return;
        }
        Vg.hole(g, x, y, size, size);
        icons.add(new Icon(stack, x, y, size, background));
    }

    private static ItemStack stackOf(Item item) {
        try {
            return new ItemStack(item);
        } catch (RuntimeException notBoundYet) {
            return ItemStack.EMPTY;
        }
    }

    @Override
    protected void drawGameLayer(GuiGraphicsExtractor g) {
        for (Icon icon : icons) {
            g.fill(icon.x(), icon.y(), icon.x() + icon.size(), icon.y() + icon.size(), icon.background());
            g.pose().pushMatrix();
            g.pose().translate(icon.x(), icon.y());
            g.pose().scale(icon.size() / 16.0f, icon.size() / 16.0f);
            g.item(icon.stack(), 0, 0);
            g.pose().popMatrix();
        }
    }

    @Override
    protected void commit() {
        DropperUtilsConfig.save();
    }

    @Override
    protected boolean type(String typed, boolean erase) {
        if (erase) {
            if (query.isEmpty()) return true;
            query = query.substring(0, query.offsetByCodePoints(query.length(), -1));
        } else {
            if (query.length() >= 40) return true;
            query += typed;
        }
        filter();
        return true;
    }

    @Override
    protected boolean scroll(int mouseX, int mouseY, double amount) {
        firstRow = Math.max(0, Math.min(lastRow(), firstRow - (int) Math.signum(amount)));
        return true;
    }
}
