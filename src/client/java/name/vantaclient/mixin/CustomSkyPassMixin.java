package name.vantaclient.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import name.vantaclient.client.render.CustomSky;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

/**
 * The sky is one render pass that starts by clearing its target. The custom sky is drawn just before that
 * pass, on a target cleared to the fog colour by hand, and the pass then keeps what is there.
 */
@Mixin(LevelRenderer.class)
public abstract class CustomSkyPassMixin {
    private static final String CREATE_PASS = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass("
            + "Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;"
            + "Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/Optional;)"
            + "Lcom/mojang/renderpearl/api/commands/RenderPass;";

    @Shadow @Final private LevelTargetBundle targets;
    @Shadow @Final private LevelRenderState levelRenderState;

    @Inject(method = "lambda$addSkyPass$0", at = @At(value = "INVOKE", target = CREATE_PASS))
    private void vanta$drawCustomSky(CallbackInfo ci) {
        CustomSky.beginFrame();
        if (levelRenderState.skyRenderState.skybox != DimensionType.Skybox.OVERWORLD || !CustomSky.active()) return;
        RenderTarget sky = targets.sky.get();
        RenderSystem.getDevice().createCommandEncoder()
                .clearColorTexture(sky.getColorTexture(), levelRenderState.cameraRenderState.fogData.color);
        CustomSky.render(sky, ((GameRendererAccessor) Minecraft.getInstance().gameRenderer).vanta$resourcePool());
    }

    @ModifyArg(method = "lambda$addSkyPass$0", at = @At(value = "INVOKE", target = CREATE_PASS), index = 3)
    private Optional<?> vanta$keepCustomSky(Optional<?> clear) {
        return CustomSky.drewThisFrame() ? Optional.empty() : clear;
    }
}
