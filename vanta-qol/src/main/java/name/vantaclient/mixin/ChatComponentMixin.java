package name.vantaclient.mixin;

import name.vantaclient.client.feature.ChatTimestampsFeature;
import name.vantaclient.client.feature.ChatToolsFeature;
import name.vantaclient.client.util.ChatLog;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @Shadow
    private List<GuiMessage> allMessages;

    @Shadow
    protected abstract void refreshTrimmedMessages();

    /**
     * Runs once for every line added to chat: records it for search, merges it into the previous line
     * when it repeats that line, and then adds the timestamp.
     */
    @ModifyVariable(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private Component vanta$processMessage(Component message) {
        if (message == null) return null;
        Component result = message;
        if (ChatToolsFeature.INSTANCE.isEnabled()) {
            int repeats = ChatLog.record(message.getString(), System.currentTimeMillis());
            if (repeats > 1 && ChatToolsFeature.collapseDuplicates() && !allMessages.isEmpty()) {
                // The previous line is the same text: drop it and show this one with a counter.
                allMessages.remove(0);
                refreshTrimmedMessages();
                result = message.copy().append(
                        Component.literal(" (x" + repeats + ")").withStyle(ChatFormatting.GRAY));
            }
        }
        if (ChatTimestampsFeature.INSTANCE.isEnabled()) {
            result = ChatTimestampsFeature.decorateMessage(result);
        }
        return result;
    }

    /** Vanilla keeps 100 lines; Chat Tools raises that limit. */
    @ModifyConstant(
            method = {"addMessageToDisplayQueue", "addMessageToQueue"},
            constant = @Constant(intValue = 100),
            require = 0
    )
    private int vanta$historyLimit(int vanilla) {
        return ChatToolsFeature.historyLines();
    }

    /** A cleared chat must not merge the next line into one that is no longer shown. */
    @Inject(method = "clearMessages", at = @At("HEAD"), require = 0)
    private void vanta$clearedChat(boolean clearHistory, CallbackInfo ci) {
        ChatLog.breakRun();
    }
}
