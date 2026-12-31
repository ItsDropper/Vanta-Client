package name.vantaclient.client.feature;

public final class CustomSkyFeature extends ToggleFeature {
    public static final CustomSkyFeature INSTANCE = new CustomSkyFeature();

    private CustomSkyFeature() {
        super("Custom Sky", "Turns a PNG of your own into the sky.", Category.VISUAL,
                config -> config.customSky, (config, value) -> config.customSky = value);
    }
}
