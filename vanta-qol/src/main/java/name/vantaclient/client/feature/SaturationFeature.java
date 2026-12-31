package name.vantaclient.client.feature;

import name.vantaclient.client.config.DropperUtilsConfig;

public class SaturationFeature extends Feature {

    public static final SaturationFeature INSTANCE = new SaturationFeature();

    private SaturationFeature() {
        super(
                "Saturation",
                "Displays your current saturation level.",
                Category.HUD
        );
    }

    /**
     * How many pixels of saturation icon {@code index} (counted from the right) are filled, out of 9.
     * Each icon holds two points and fills from the right in quarters, like the hunger bar under it.
     */
    public static int fillWidth(float saturation, int index) {
        float share = Math.min(1.0f, saturation / 2.0f - index);
        if (!(share > 0.0f)) return 0;
        return 1 + 2 * (int) Math.ceil(share * 4.0f);
    }

    @Override
    public void onEnable() {

    }

    @Override
    public void onDisable() {

    }
    @Override
    public void saveConfig() {
        DropperUtilsConfig.get().saturation = isEnabled();
    }

    @Override
    public void loadConfig() {
        setEnabled(DropperUtilsConfig.get().saturation);
    }
}