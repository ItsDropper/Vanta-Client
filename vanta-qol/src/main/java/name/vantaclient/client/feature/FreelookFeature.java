package name.vantaclient.client.feature;

public final class FreelookFeature extends ToggleFeature {
    public static final FreelookFeature INSTANCE = new FreelookFeature();

    private FreelookFeature() {
        super("Freelook", "Hold Left Alt to look around without turning. Some servers do not allow it.", Category.MISC,
                config -> config.freelook, (config, value) -> config.freelook = value);
    }
}
