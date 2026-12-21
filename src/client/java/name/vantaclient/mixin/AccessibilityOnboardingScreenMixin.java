package name.vantaclient.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Skips vanilla's first-launch accessibility screen. The narrator question is asked instead by a
 * card inside the Vanta title lobby, so the first thing a new player sees is the world.
 */
@Mixin(AccessibilityOnboardingScreen.class)
public abstract class AccessibilityOnboardingScreenMixin {
    @Inject(method = "init", at = @At("HEAD"), cancellable = true)
    private void vanta$goToLobby(CallbackInfo ci) {
        Minecraft.getInstance().gui.setScreen(new TitleScreen());
        ci.cancel();
    }
}
