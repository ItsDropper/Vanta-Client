package name.vantaclient.client.feature;

public final class CrosshairFeature extends ToggleFeature {
    public static final CrosshairFeature INSTANCE = new CrosshairFeature();

    private CrosshairFeature() {
        super("Crosshair", "Draw your own crosshair pixel by pixel.", Category.VISUAL,
                config -> config.crosshair, (config, value) -> config.crosshair = value);
    }
}
