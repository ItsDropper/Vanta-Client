package name.vantaclient.client.hudeditor;

import name.vantaclient.api.RegisteredHud;
import name.vantaclient.api.hud.VantaHudElement;
import name.vantaclient.api.VantaClientApi;
import name.vantaclient.client.config.VantaClientPreferences;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Adapts a public API HUD into the same positioning and editor pipeline as native elements. */
final class RegisteredHudElement extends HudElement {
    private final RegisteredHud registration;
    private final String backgroundId;

    RegisteredHudElement(RegisteredHud registration) {
        super(normalize(registration.element().initialX()),
                normalize(registration.element().initialY()));
        this.registration = registration;
        this.backgroundId = "mod." + registration.modId() + "." + registration.element().id();
        this.scale = clampScale(registration.element().initialScale());
        var saved = VantaClientPreferences.get().apiHudPositions.get(backgroundId);
        if (saved != null) {
            this.xPercent = normalize(saved.x);
            this.yPercent = normalize(saved.y);
            this.scale = clampScale(saved.scale);
        }
    }

    VantaHudElement element() {
        return registration.element();
    }

    boolean represents(RegisteredHud candidate) {
        return registration.modId().equals(candidate.modId())
                && registration.element() == candidate.element();
    }

    @Override
    public String getDisplayName() {
        return registration.element().displayName();
    }

    @Override
    public String getBackgroundId() {
        return backgroundId;
    }

    @Override
    public boolean shouldRender() {
        return isPlaced() && registration.element().isEnabled();
    }

    @Override
    public boolean isPlaced() {
        return VantaClientPreferences.get().isHudPlaced(backgroundId);
    }

    @Override
    public void setPlaced(boolean placed) {
        VantaClientPreferences.get().setHudPlaced(backgroundId, placed);
    }

    @Override
    public String getCategory() {
        String modId = registration.modId();
        for (var mod : VantaClientApi.getRegisteredMods()) {
            if (mod.id().equals(modId)) return mod.displayName();
        }
        return modId;
    }

    @Override
    protected void renderElement(GuiGraphicsExtractor graphics) {
        registration.element().render(graphics);
    }

    @Override
    public int getWidth() {
        return Math.max(1, registration.element().getWidth());
    }

    @Override
    public int getHeight() {
        return Math.max(1, registration.element().getHeight());
    }

    @Override
    public void savePosition() {
        remember();
        registration.element().onPositionChanged(xPercent, yPercent);
    }

    @Override
    public void setScale(float value) {
        super.setScale(value);
        remember();
        registration.element().onScaleChanged(scale);
    }

    private void remember() {
        var preferences = VantaClientPreferences.get();
        preferences.apiHudPositions.put(backgroundId,
                new VantaClientPreferences.HudPosition(xPercent, yPercent, scale));
        VantaClientPreferences.save();
    }

    private static float normalize(float value) {
        return Float.isFinite(value) ? Math.max(0.0f, Math.min(1.0f, value)) : 0.05f;
    }
}
