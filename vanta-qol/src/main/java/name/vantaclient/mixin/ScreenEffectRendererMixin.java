package name.vantaclient.mixin;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.LowFireFeature;

import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import com.mojang.blaze3d.vertex.PoseStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public class ScreenEffectRendererMixin {

    @Inject(
            method = "submitFire",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void lowerFire(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            TextureAtlasSprite sprite,
            CallbackInfo ci
    ) {

        if (!LowFireFeature.INSTANCE.isEnabled()) {
            return;
        }

        if (LowFireFeature.isOverlayHidden()) {
            ci.cancel();
            return;
        }

        float slider = DropperUtilsConfig.get().lowFireHeight;

        float height = slider * 0.5f;

        poseStack.translate(
                0.0f,
                -height,
                0.0f
        );

    }
}