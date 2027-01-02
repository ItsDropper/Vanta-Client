package name.vantaclient.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where a head is turning to, so a jump in a replay can finish the turn at once. */
@Mixin(LivingEntity.class)
public interface LivingHeadAccessor {
    @Accessor("lerpYHeadRot")
    double vanta$headTarget();

    @Accessor("lerpHeadSteps")
    int vanta$headSteps();

    @Accessor("lerpHeadSteps")
    void vanta$setHeadSteps(int steps);
}
