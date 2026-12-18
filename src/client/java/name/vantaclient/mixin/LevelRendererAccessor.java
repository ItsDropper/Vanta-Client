package name.vantaclient.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read-only access to the world currently owned by vanilla's renderer. */
@Mixin(LevelRenderer.class)
public interface LevelRendererAccessor {
    @Accessor("level")
    ClientLevel vanta$getLevel();
}
