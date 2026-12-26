package name.vantaclient.mixin;

import name.vantaclient.client.gui.lobby.VantaLobbyWorld;
import name.vantaclient.client.util.ClientPerformanceMetrics;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {

    // Minecraft 26.1 splits a frame into update -> extract -> render. The synthetic title level has to be
    // installed for update and extract too, otherwise the level renderer extracts nothing for the lobby.
    @Inject(method = "update", at = @At("HEAD"))
    private void vanta$beginTitleWorldUpdate(CallbackInfo ci) {
        VantaLobbyWorld.beginFrame();
    }

    @ModifyVariable(method = "update", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean vanta$enableTitleWorldUpdate(boolean renderLevel) {
        return renderLevel || VantaLobbyWorld.shouldRenderTitleWorld();
    }

    @Inject(method = "update", at = @At("RETURN"))
    private void vanta$endTitleWorldUpdate(CallbackInfo ci) {
        VantaLobbyWorld.endFrame();
    }

    @Inject(method = "extract", at = @At("HEAD"))
    private void vanta$beginTitleWorldExtract(CallbackInfo ci) {
        VantaLobbyWorld.beginFrame();
    }

    @ModifyVariable(method = "extract", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean vanta$enableTitleWorldExtract(boolean renderLevel) {
        return renderLevel || VantaLobbyWorld.shouldRenderTitleWorld();
    }

    // The GUI must see the real (level-less) client state, so restore before it is extracted.
    @Inject(method = "extract", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;extractGui(Lnet/minecraft/client/DeltaTracker;ZZ)V"))
    private void vanta$endTitleWorldExtract(CallbackInfo ci) {
        VantaLobbyWorld.endFrame();
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void vanta$beginTitleWorld(CallbackInfo ci) {
        VantaLobbyWorld.beginFrame();
    }

    // Minecraft computes this argument before beginFrame can install the synthetic title level.
    // Force the world-render path only for the active title lobby; preserve vanilla elsewhere.
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean vanta$enableTitleWorldRender(boolean renderLevel) {
        return renderLevel || VantaLobbyWorld.shouldRenderTitleWorld();
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/fog/FogRenderer;endFrame()V"))
    private void vanta$finishTitleWorldAfterTerrain(CallbackInfo ci) {
        VantaLobbyWorld.endFrame();
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
    private void vanta$drawHudShapesUnderGui(CallbackInfo ci) {
        name.vantaclient.client.gui.nvg.NanoVgContext.flushUnderlay();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void vanta$endTitleWorldFallback(CallbackInfo ci) {
        VantaLobbyWorld.endFrame();
        name.vantaclient.client.gui.nvg.NanoVgContext.flush();
    }

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void dropperutils$beginWorldRender(CallbackInfo ci) {
        ClientPerformanceMetrics.beginWorldRender();
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void dropperutils$endWorldRender(CallbackInfo ci) {
        ClientPerformanceMetrics.endWorldRender();
        VantaLobbyWorld.markWorldRendered();
    }
}
