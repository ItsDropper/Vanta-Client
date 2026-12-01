package name.vantaclient.client.hudpack;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.VantaClientApi;

/**
 * The Vanta HUD pack: a few small quality-of-life HUDs that ship with the client but register
 * through the same public API as any add-on, so they show up in the HUD library under their own name.
 */
public final class VantaHudPack {
    public static final String MOD_ID = "vanta-hud";

    private VantaHudPack() {
    }

    public static void register() {
        VantaClientApi.registerMod(ModDescriptor.builder(MOD_ID, "Vanta HUD")
                .description("Small quality-of-life HUDs: coordinates, direction, speed and a clock.")
                .build());
        VantaClientApi.registerHud(MOD_ID, TextHud.coordinates());
        VantaClientApi.registerHud(MOD_ID, TextHud.direction());
        VantaClientApi.registerHud(MOD_ID, TextHud.speed());
        VantaClientApi.registerHud(MOD_ID, TextHud.clock());
    }
}
