package name.vantaclient.client.feature;

public final class TntTimerFeature extends ToggleFeature {
    public static final TntTimerFeature INSTANCE = new TntTimerFeature();

    private TntTimerFeature() {
        super("TNT Timer", "Shows the seconds left above lit TNT.", Category.VISUAL,
                config -> config.tntTimer, (config, value) -> config.tntTimer = value);
    }
}
