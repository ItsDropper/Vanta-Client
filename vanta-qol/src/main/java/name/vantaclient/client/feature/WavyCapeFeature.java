package name.vantaclient.client.feature;

public final class WavyCapeFeature extends ToggleFeature {
    public static final WavyCapeFeature INSTANCE = new WavyCapeFeature();

    private WavyCapeFeature() {
        super("Wavy Capes", "Capes ripple like cloth instead of swinging like a board.", Category.VISUAL,
                config -> config.wavyCape, (config, value) -> config.wavyCape = value);
    }
}
