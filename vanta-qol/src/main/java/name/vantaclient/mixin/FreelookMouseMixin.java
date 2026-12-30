package name.vantaclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import name.vantaclient.client.util.FreelookCamera;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MouseHandler.class)
public abstract class FreelookMouseMixin {
    @WrapOperation(method = "turnPlayer",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void vanta$turnCamera(LocalPlayer player, double x, double y, Operation<Void> original) {
        if (FreelookCamera.active()) FreelookCamera.turn(x, y);
        else original.call(player, x, y);
    }
}
