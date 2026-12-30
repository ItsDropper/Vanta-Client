package name.vantaclient.client.feature;

public final class LowShieldFeature extends ToggleFeature {
    public static final LowShieldFeature INSTANCE = new LowShieldFeature();

    private LowShieldFeature() {
        super("Low Shield", "Holds your shield lower so it blocks less of the screen.", Category.VISUAL,
                config -> config.lowShield, (config, value) -> config.lowShield = value);
    }
}
