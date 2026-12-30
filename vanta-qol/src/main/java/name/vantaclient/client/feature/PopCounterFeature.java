package name.vantaclient.client.feature;

public final class PopCounterFeature extends ToggleFeature {
    public static final PopCounterFeature INSTANCE = new PopCounterFeature();

    private PopCounterFeature() {
        super("Pop Counter", "Counts the totems each nearby player has popped.", Category.HUD,
                config -> config.popCounter, (config, value) -> config.popCounter = value);
    }
}
