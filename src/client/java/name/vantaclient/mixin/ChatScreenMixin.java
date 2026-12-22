package name.vantaclient.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import name.vantaclient.client.feature.ChatToolsFeature;
import name.vantaclient.client.gui.VantaChatSearchScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ctrl+F (Cmd+F on macOS) in the chat screen opens the chat search. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void vanta$openSearch(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (!ChatToolsFeature.INSTANCE.isEnabled()) return;
        int shortcut = InputConstants.MOD_CONTROL | InputConstants.MOD_SUPER;
        if (event.key() != InputConstants.KEY_F || (event.modifiers() & shortcut) == 0) return;
        Minecraft client = Minecraft.getInstance();
        client.gui.setScreen(new VantaChatSearchScreen((ChatScreen) (Object) this));
        cir.setReturnValue(true);
    }
}
