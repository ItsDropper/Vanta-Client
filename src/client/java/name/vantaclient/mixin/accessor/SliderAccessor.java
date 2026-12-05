package name.vantaclient.mixin.accessor;

import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reads a vanilla slider's 0..1 value so Vanta can draw it itself. */
@Mixin(AbstractSliderButton.class)
public interface SliderAccessor {
    @Accessor("value")
    double vanta$value();
}
