package name.vantaclient.mixin;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.BlockHighlightFeature;
import name.vantaclient.client.util.Palette;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The outline's color and thickness are plain arguments, so they are all that changes. */
@Mixin(LevelRenderer.class)
public abstract class BlockOutlineMixin {
    @ModifyVariable(method = "renderHitOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int vanta$outlineColor(int color) {
        return BlockHighlightFeature.INSTANCE.isEnabled()
                ? Palette.rgb(DropperUtilsConfig.get().blockHighlightColor) : color;
    }

    @ModifyVariable(method = "renderHitOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float vanta$outlineWidth(float width) {
        return BlockHighlightFeature.INSTANCE.isEnabled()
                ? width * DropperUtilsConfig.get().blockHighlightWidth / 2.0f : width;
    }
}
