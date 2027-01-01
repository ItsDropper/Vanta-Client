package name.vantaclient.client.init;

import name.vantaclient.client.hud.HudRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;

public class HudRegistration {

    public static void register() {

        // Attached around the chat, not the hotbar: the game skips the hotbar's layer in spectator mode,
        // which left the HUD's backgrounds on screen with nothing written on them.
        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("dropperutils", "screen_overlays"),
                (graphics, tickCounter) -> name.vantaclient.client.render.ScreenOverlays.render(graphics)
        );

        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("dropperutils", "hud_editor"),
                (graphics, tickCounter) -> HudRenderer.render(graphics)
        );

        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("dropperutils", "replay"),
                (graphics, tickCounter) -> name.vantaclient.client.replay.ReplayHud.render(graphics)
        );

    }
}