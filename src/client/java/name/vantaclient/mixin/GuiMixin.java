package name.vantaclient.mixin;

import name.vantaclient.client.feature.SaturationFeature;
import name.vantaclient.client.hud.VanillaHudElement;
import name.vantaclient.client.hud.HudBackgroundRenderer;
import name.vantaclient.client.hud.HudRenderer;
import name.vantaclient.client.platform.ClientPlatform;
import name.vantaclient.client.hud.VanillaHudLayout;
import name.vantaclient.client.gui.VantaNotificationManager;
import name.vantaclient.client.gui.lobby.VantaLobbyWorld;
import net.minecraft.client.gui.screens.TitleScreen;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;


@Mixin(Hud.class)
public class GuiMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void vanta$hideGameplayHudInTitleWorld(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (VantaLobbyWorld.showsLobby(mc.gui.screen()) && VantaLobbyWorld.isActive()) ci.cancel();
    }

    /** Set -Dvanta.client.loaderHud=true to re-enable custom HUD rendering on VantaLoader. */
    private static final boolean LOADER_HUD_ENABLED = Boolean.getBoolean("vanta.client.loaderHud");
    private static final Identifier SATURATION_TEXTURE =
            Identifier.fromNamespaceAndPath("dropperutils", "textures/gui/saturation.png");

    @Inject(method = "extractFood", at = @At("TAIL"))
    private void renderSaturation(
            GuiGraphicsExtractor guiGraphics,
            Player player,
            int i,
            int j,
            CallbackInfo ci
    ) {
        if (!SaturationFeature.INSTANCE.isEnabled()) {
            return;
        }

        float saturation = player.getFoodData().getSaturationLevel();
        for (int icon = 0; icon < 10; icon++) {
            int width = SaturationFeature.fillWidth(saturation, icon);
            if (width == 0) break;
            guiGraphics.blit(
                    RenderPipelines.GUI_TEXTURED,
                    SATURATION_TEXTURE,
                    j - icon * 8 - 9 + 9 - width,
                    i,
                    9 - width,
                    0,
                    width,
                    9,
                    9,
                    9
            );
        }
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void renderVantaHudBackgrounds(
            GuiGraphicsExtractor graphics,
            DeltaTracker deltaTracker,
            CallbackInfo ci
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        if (!ClientPlatform.isFabric() && !LOADER_HUD_ENABLED) return;
        if (name.vantaclient.client.replay.ReplayPlayer.get().active()) return;
        HudBackgroundRenderer.render(graphics);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void renderVantaClientHud(
            GuiGraphicsExtractor graphics,
            DeltaTracker deltaTracker,
            CallbackInfo ci
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (ClientPlatform.isFabric() || !LOADER_HUD_ENABLED
                || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        HudRenderer.render(graphics);
    }

    @Inject(
            method = "extractRenderState",
            at = @At("TAIL")
    )
    private void renderVantaNotifications(
            GuiGraphicsExtractor guiGraphics,
            DeltaTracker deltaTracker,
            CallbackInfo ci
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        VantaNotificationManager.render(guiGraphics,
                mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
    }

    @Inject(method = "extractCrosshair", at = @At("HEAD"))
    private void vanta$pushCrosshair(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        VanillaHudLayout.push(graphics, VanillaHudElement.Part.CROSSHAIR);
    }

    @Inject(method = "extractCrosshair", at = @At("TAIL"))
    private void vanta$popCrosshair(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        VanillaHudLayout.pop(graphics);
    }

    @Inject(method = "extractItemHotbar", at = @At("HEAD"))
    private void vanta$pushHotbar(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        VanillaHudLayout.push(graphics, VanillaHudElement.Part.HOTBAR);
    }

    @Inject(method = "extractItemHotbar", at = @At("TAIL"))
    private void vanta$popHotbar(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        VanillaHudLayout.pop(graphics);
    }

    @Inject(method = "extractHearts", at = @At("HEAD"))
    private void vanta$pushHealth(
            GuiGraphicsExtractor graphics, Player player, int x, int y, int lines,
            int regeneratingHeartIndex, float maxHealth, int lastHealth,
            int health, int absorption, boolean blinking, CallbackInfo ci) {
        VanillaHudLayout.push(graphics, VanillaHudElement.Part.HEALTH);
    }

    @Inject(method = "extractHearts", at = @At("TAIL"))
    private void vanta$popHealth(
            GuiGraphicsExtractor graphics, Player player, int x, int y, int lines,
            int regeneratingHeartIndex, float maxHealth, int lastHealth,
            int health, int absorption, boolean blinking, CallbackInfo ci) {
        VanillaHudLayout.pop(graphics);
    }

    @Inject(method = "extractArmor", at = @At("HEAD"))
    private static void vanta$pushArmor(
            GuiGraphicsExtractor graphics, Player player, int y, int x, int healthBarLines,
            int arg5, CallbackInfo ci) {
        VanillaHudLayout.push(graphics, VanillaHudElement.Part.ARMOR);
    }

    @Inject(method = "extractArmor", at = @At("TAIL"))
    private static void vanta$popArmor(
            GuiGraphicsExtractor graphics, Player player, int y, int x, int healthBarLines,
            int arg5, CallbackInfo ci) {
        VanillaHudLayout.pop(graphics);
    }

    @Inject(method = "extractFood", at = @At("HEAD"))
    private static void vanta$pushFood(
            GuiGraphicsExtractor graphics, Player player, int top, int right, CallbackInfo ci) {
        VanillaHudLayout.push(graphics, VanillaHudElement.Part.FOOD);
    }

    @Inject(method = "extractFood", at = @At("TAIL"))
    private static void vanta$popFood(
            GuiGraphicsExtractor graphics, Player player, int top, int right, CallbackInfo ci) {
        VanillaHudLayout.pop(graphics);
    }

    @Inject(method = "extractAirBubbles", at = @At("HEAD"))
    private static void vanta$pushAir(
            GuiGraphicsExtractor graphics, Player player, int heartCount, int top, int left, CallbackInfo ci) {
        VanillaHudLayout.push(graphics, VanillaHudElement.Part.AIR);
    }

    @Inject(method = "extractAirBubbles", at = @At("TAIL"))
    private static void vanta$popAir(
            GuiGraphicsExtractor graphics, Player player, int heartCount, int top, int left, CallbackInfo ci) {
        VanillaHudLayout.pop(graphics);
    }

    @Inject(method = "extractEffects", at = @At("HEAD"))
    private void vanta$pushEffects(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        VanillaHudLayout.push(graphics, VanillaHudElement.Part.EFFECTS);
    }

    @Inject(method = "extractEffects", at = @At("TAIL"))
    private void vanta$popEffects(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        VanillaHudLayout.pop(graphics);
    }



    @Redirect(
            method = "extractHotbarAndDecorations",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V"
            )
    )
    private void vanta$renderExperienceLevel(
            GuiGraphicsExtractor graphics,
            Font font,
            int level
    ) {
        VanillaHudLayout.push(graphics, VanillaHudElement.Part.EXPERIENCE);
        try {
            net.minecraft.client.gui.contextualbar.ContextualBar
                    .extractExperienceLevel(graphics, font, level);
        } finally {
            VanillaHudLayout.pop(graphics);
        }
    }

    @Inject(method = "extractVehicleHealth", at = @At("HEAD"))
    private void vanta$pushMountHealth(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        VanillaHudLayout.push(graphics, VanillaHudElement.Part.MOUNT_HEALTH);
    }

    @Inject(method = "extractVehicleHealth", at = @At("TAIL"))
    private void vanta$popMountHealth(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        VanillaHudLayout.pop(graphics);
    }

    @Inject(method = "extractScoreboardSidebar", at = @At("HEAD"))
    private void vanta$pushScoreboard(
            GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        VanillaHudLayout.push(graphics, VanillaHudElement.Part.SCOREBOARD);
    }

    @Inject(method = "extractScoreboardSidebar", at = @At("TAIL"))
    private void vanta$popScoreboard(
            GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        VanillaHudLayout.pop(graphics);
    }

    @Inject(method = "extractBossOverlay", at = @At("HEAD"))
    private void vanta$pushBossBar(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        VanillaHudLayout.push(graphics, VanillaHudElement.Part.BOSS_BAR);
    }

    @Inject(method = "extractBossOverlay", at = @At("TAIL"))
    private void vanta$popBossBar(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        VanillaHudLayout.pop(graphics);
    }
}
