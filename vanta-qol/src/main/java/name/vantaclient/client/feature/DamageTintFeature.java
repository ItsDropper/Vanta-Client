package name.vantaclient.client.feature;

public final class DamageTintFeature extends ToggleFeature {
    public static final DamageTintFeature INSTANCE = new DamageTintFeature();

    private DamageTintFeature() {
        super("Damage Tint", "Tints the screen edges when you take damage.", Category.VISUAL,
                config -> config.damageTint, (config, value) -> config.damageTint = value);
    }
}
