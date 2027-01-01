package name.vantaclient.client.feature;

public final class HitboxFeature extends ToggleFeature {
    public static final HitboxFeature INSTANCE = new HitboxFeature();

    private HitboxFeature() {
        super("Hitboxes", "Clean hitboxes around nearby players and mobs.", Category.VISUAL,
                config -> config.hitboxes, (config, value) -> config.hitboxes = value);
    }
}
