package name.vantaclient.client.feature;

import name.vantaclient.client.config.DropperUtilsConfig;

public class MotionBlurFeature extends Feature {
    public static final MotionBlurFeature INSTANCE = new MotionBlurFeature();

    private static volatile Runnable rendererReset = () -> {};

    /** Installed by the client: drops the blur renderer's cached history and uniform buffer. */
    public static void setRendererReset(Runnable reset) {
        rendererReset = java.util.Objects.requireNonNull(reset, "reset");
    }

    private static void resetRenderer() {
        rendererReset.run();
    }

    private MotionBlurFeature() {
        super("Motion Blur", "Film-like camera motion blur: smooth when you turn, sharp when you stop.", Category.VISUAL);
    }

    public static int getAmount() { return DropperUtilsConfig.get().motionBlurAmount; }

    public static void setAmount(int value) {
        DropperUtilsConfig.get().motionBlurAmount = Math.max(0, Math.min(value, 100));
        DropperUtilsConfig.save();
    }

    @Override
    public void onEnable() {
        DropperUtilsConfig.get().motionBlur = true;
        DropperUtilsConfig.save();
        resetRenderer();
    }

    @Override
    public void onDisable() {
        DropperUtilsConfig.get().motionBlur = false;
        DropperUtilsConfig.save();
        resetRenderer();
    }

    @Override
    public void loadConfig() {
        setEnabled(DropperUtilsConfig.get().motionBlur);
    }
}
