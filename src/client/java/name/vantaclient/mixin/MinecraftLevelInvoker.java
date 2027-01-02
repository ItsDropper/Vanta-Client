package name.vantaclient.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface MinecraftLevelInvoker {
    @Invoker("updateLevelInEngines")
    void vanta$updateLevelInEngines(ClientLevel level);
}
