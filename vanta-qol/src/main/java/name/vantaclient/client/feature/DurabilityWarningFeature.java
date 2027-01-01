package name.vantaclient.client.feature;

public final class DurabilityWarningFeature extends ToggleFeature {
    public static final DurabilityWarningFeature INSTANCE = new DurabilityWarningFeature();

    private DurabilityWarningFeature() {
        super("Durability Warning", "Warns you before your tool or armor breaks.", Category.HUD,
                config -> config.durabilityWarning, (config, value) -> config.durabilityWarning = value);
    }
}
