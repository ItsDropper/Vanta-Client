package name.vantaclient.client.feature;

import name.vantaclient.client.config.DropperUtilsConfig;

public class ReplayFeature extends Feature {
    public static final ReplayFeature INSTANCE = new ReplayFeature();

    private ReplayFeature() {
        super("Replay", "Record your world, save the last moments, and watch them from any angle.", Category.VISUAL);
    }

    @Override
    public void onEnable() {
        DropperUtilsConfig.get().replay = true;
        DropperUtilsConfig.save();
    }

    @Override
    public void onDisable() {
        DropperUtilsConfig.get().replay = false;
        DropperUtilsConfig.save();
    }

    @Override
    public void loadConfig() {
        setEnabled(DropperUtilsConfig.get().replay);
    }
}
