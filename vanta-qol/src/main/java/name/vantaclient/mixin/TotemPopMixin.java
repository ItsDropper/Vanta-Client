package name.vantaclient.mixin;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.TotemPopFeature;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public abstract class TotemPopMixin {
    @Inject(method = "renderItemActivationAnimation", at = @At("HEAD"), cancellable = true)
    private void vanta$hidePop(CallbackInfo ci) {
        if (TotemPopFeature.INSTANCE.isEnabled() && DropperUtilsConfig.get().totemPopScale <= 0) ci.cancel();
    }

    @ModifyArg(method = "renderItemActivationAnimation", index = 0,
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V"))
    private float vanta$popWidth(float value) {
        return vanta$scaled(value);
    }

    @ModifyArg(method = "renderItemActivationAnimation", index = 1,
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V"))
    private float vanta$popHeight(float value) {
        return vanta$scaled(value);
    }

    @ModifyArg(method = "renderItemActivationAnimation", index = 2,
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V"))
    private float vanta$popDepth(float value) {
        return vanta$scaled(value);
    }

    private static float vanta$scaled(float value) {
        return TotemPopFeature.INSTANCE.isEnabled()
                ? value * DropperUtilsConfig.get().totemPopScale / 100.0f : value;
    }
}
