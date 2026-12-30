package name.vantaclient.client.feature;

public final class TotemPopFeature extends ToggleFeature {
    public static final TotemPopFeature INSTANCE = new TotemPopFeature();

    private TotemPopFeature() {
        super("Totem Pop Size", "Shrinks or hides the totem animation that covers the screen.", Category.VISUAL,
                config -> config.totemPop, (config, value) -> config.totemPop = value);
    }
}
