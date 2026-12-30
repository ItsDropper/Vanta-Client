package name.vantaclient.client.feature;

public final class CooldownHudFeature extends ToggleFeature {
    public static final CooldownHudFeature INSTANCE = new CooldownHudFeature();

    private CooldownHudFeature() {
        super("Cooldown HUD", "Counts down pearls, wind charges, shields and other cooldowns.", Category.HUD,
                config -> config.cooldownHud, (config, value) -> config.cooldownHud = value);
    }
}
