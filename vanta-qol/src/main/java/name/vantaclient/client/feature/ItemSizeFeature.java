package name.vantaclient.client.feature;

public final class ItemSizeFeature extends ToggleFeature {
    public static final ItemSizeFeature INSTANCE = new ItemSizeFeature();

    private ItemSizeFeature() {
        super("Item Size", "Changes how big your held items are and where they sit.", Category.VISUAL,
                config -> config.itemSize, (config, value) -> config.itemSize = value);
    }
}
