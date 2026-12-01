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
        super("Motion Blur", "Temporal frame-blending motion blur with adjustable persistence.", Category.VISUAL);
    }

    public static float getStrength() { return DropperUtilsConfig.get().motionBlurStrength; }

    public static void setStrength(float value) {
        DropperUtilsConfig.get().motionBlurStrength = Math.max(0.0f, Math.min(value, 0.95f));
        DropperUtilsConfig.save();
        resetRenderer();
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
