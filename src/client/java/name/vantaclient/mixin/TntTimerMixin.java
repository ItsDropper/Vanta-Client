package name.vantaclient.mixin;

import name.vantaclient.client.feature.TntTimerFeature;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives lit TNT a name tag holding the seconds left, drawn like any other name tag. */
@Mixin(EntityRenderer.class)
public abstract class TntTimerMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void vanta$tntTimer(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
        if (!(entity instanceof PrimedTnt tnt) || !TntTimerFeature.INSTANCE.isEnabled()) return;
        float seconds = Math.max(0.0f, (tnt.getFuse() - partialTick) / 20.0f);
        ChatFormatting color = seconds > 2.0f ? ChatFormatting.WHITE
                : seconds > 1.0f ? ChatFormatting.GOLD : ChatFormatting.RED;
        state.nameTag = Component.literal(String.format(java.util.Locale.ROOT, "%.1f", seconds)).withStyle(color);
        state.nameTagAttachment = new Vec3(0.0, tnt.getBbHeight(), 0.0);
    }
}
