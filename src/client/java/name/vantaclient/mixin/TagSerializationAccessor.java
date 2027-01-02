package name.vantaclient.mixin;

import net.minecraft.core.Registry;
import net.minecraft.tags.TagNetworkSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(TagNetworkSerialization.class)
public interface TagSerializationAccessor {
    @Invoker("serializeToNetwork")
    static <T> TagNetworkSerialization.NetworkPayload vanta$serialize(Registry<T> registry) {
        throw new AssertionError();
    }
}
