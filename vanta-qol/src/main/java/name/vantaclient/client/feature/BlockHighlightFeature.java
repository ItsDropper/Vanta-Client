package name.vantaclient.client.feature;

public final class BlockHighlightFeature extends ToggleFeature {
    public static final BlockHighlightFeature INSTANCE = new BlockHighlightFeature();

    private BlockHighlightFeature() {
        super("Block Highlight", "Your color and thickness for the outline of the block you aim at.", Category.VISUAL,
                config -> config.blockHighlight, (config, value) -> config.blockHighlight = value);
    }
}
