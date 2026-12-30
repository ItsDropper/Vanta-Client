package name.vantaclient.client.feature;

public final class HitColorFeature extends ToggleFeature {
    public static final HitColorFeature INSTANCE = new HitColorFeature();

    private HitColorFeature() {
        super("Hit Color", "Changes the color mobs and players flash when hit.", Category.VISUAL,
                config -> config.hitColor, (config, value) -> config.hitColor = value);
    }
}
