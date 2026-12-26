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
                .description("Coordinates, direction, speed, clock, server TPS, memory, biome, "
                        + "combo, reach, held item total, inventory and a frame time graph.")
                .build());
        VantaClientApi.registerHud(MOD_ID, TextHud.coordinates());
        VantaClientApi.registerHud(MOD_ID, TextHud.direction());
        VantaClientApi.registerHud(MOD_ID, TextHud.speed());
        VantaClientApi.registerHud(MOD_ID, TextHud.clock());
        VantaClientApi.registerHud(MOD_ID, TextHud.tps());
        VantaClientApi.registerHud(MOD_ID, TextHud.memory());
        VantaClientApi.registerHud(MOD_ID, TextHud.biome());
        VantaClientApi.registerHud(MOD_ID, TextHud.combo());
        VantaClientApi.registerHud(MOD_ID, TextHud.reach());
        VantaClientApi.registerHud(MOD_ID, TextHud.itemCount());
        VantaClientApi.registerHud(MOD_ID, new InventoryHud());
        VantaClientApi.registerHud(MOD_ID, new FrameGraphHud());
        CombatTracker.register();
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> TickRate.reset());
    }
}
