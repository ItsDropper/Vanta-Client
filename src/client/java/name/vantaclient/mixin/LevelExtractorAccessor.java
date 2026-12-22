package name.vantaclient.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read-only access to the world currently owned by vanilla's level extractor. */
@Mixin(LevelExtractor.class)
public interface LevelExtractorAccessor {
    @Accessor("level")
    ClientLevel vanta$getLevel();
}
