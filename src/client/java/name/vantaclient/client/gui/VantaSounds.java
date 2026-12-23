package name.vantaclient.client.gui;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.framework.UiSound;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Vanta's interface sounds and the quiet lobby ambience. The events are defined in
 * {@code assets/vanta/sounds.json} and are deliberately not registered in the game registry, so
 * the mod stays client-only. Both can be switched off in Preferences.
 */
public final class VantaSounds {
    private static final SoundEvent CLICK = event("ui.click");
    private static final SoundEvent TOGGLE_ON = event("ui.toggle_on");
    private static final SoundEvent TOGGLE_OFF = event("ui.toggle_off");
    private static final SoundEvent AMBIENT = event("ambient.lobby");

    private static LobbyAmbience ambience;

    private VantaSounds() {}

    private static SoundEvent event(String path) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("vanta", path));
    }

    public static void play(UiSound sound) {
        if (!VantaClientPreferences.get().uiSounds) return;
        SoundEvent event = switch (sound) {
            case CLICK -> CLICK;
            case TOGGLE_ON -> TOGGLE_ON;
            case TOGGLE_OFF -> TOGGLE_OFF;
        };
        float pitch = sound == UiSound.CLICK ? 0.96f + (float) Math.random() * 0.08f : 1.0f;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(event), pitch, 1.0f));
    }

    /** Starts the lobby ambience if it is enabled and not already running. */
    public static void startLobbyAmbience() {
        if (!VantaClientPreferences.get().lobbyAmbience) return;
        Minecraft client = Minecraft.getInstance();
        if (ambience != null && !ambience.isStopped()) return;
        ambience = new LobbyAmbience();
        client.getSoundManager().play(ambience);
    }

    /** Fades in while the title screen is open and fades out and stops as soon as it is not. */
    private static final class LobbyAmbience extends AbstractTickableSoundInstance {
        private static final float TARGET = 0.32f;
        private float fade;

        LobbyAmbience() {
            super(AMBIENT, SoundSource.AMBIENT, RandomSource.create());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.0f;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        @Override
        public void tick() {
            Minecraft client = Minecraft.getInstance();
            boolean wanted = VantaClientPreferences.get().lobbyAmbience
                    && client.level == null && client.gui.screen() instanceof TitleScreen;
            fade = Math.clamp(fade + (wanted ? 0.012f : -0.04f), 0.0f, 1.0f);
            this.volume = TARGET * fade * fade;
            if (!wanted && fade <= 0.0f) stop();
        }
    }
}
