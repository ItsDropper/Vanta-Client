package name.vantaclient.api;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import name.vantaclient.api.feature.FeatureDescriptor;
import org.junit.jupiter.api.Test;

class ApiRegistryTest {
    private static FeatureDescriptor feature(String owner, String id) {
        return FeatureDescriptor.builder(owner, id, id.toUpperCase()).build();
    }

    @Test
    void duplicateModIdsAreRejected() {
        ApiRegistry registry = new ApiRegistry();
        registry.registerMod(ModDescriptor.builder("a", "A").build());
        assertThrows(IllegalArgumentException.class,
                () -> registry.registerMod(ModDescriptor.builder("a", "Other").build()));
        assertEquals("A", registry.mods().get(0).displayName());
    }

    @Test
    void modRegistrationWithConflictingFeaturesLeavesNoTrace() {
        ApiRegistry registry = new ApiRegistry();
        registry.registerMod(ModDescriptor.builder("a", "A").feature(feature("a", "x")).build());
        registry.registerFeature("a", feature("a", "y"));
        assertThrows(IllegalArgumentException.class, () -> registry.registerFeature("a", feature("a", "y")));
        assertEquals(2, registry.features().snapshot().size());
        assertEquals(1, registry.mods().size());
    }

    @Test
    void featuresRequireARegisteredMod() {
        ApiRegistry registry = new ApiRegistry();
        assertThrows(IllegalStateException.class, () -> registry.registerFeature("ghost", feature("ghost", "x")));
    }

    @Test
    void featureOwnerMustMatchTheMod() {
        ApiRegistry registry = new ApiRegistry();
        registry.registerMod(ModDescriptor.builder("a", "A").build());
        assertThrows(IllegalArgumentException.class, () -> registry.registerFeature("a", feature("b", "x")));
    }

    @Test
    void unregisterModRemovesItsFeatures() {
        ApiRegistry registry = new ApiRegistry();
        registry.registerMod(ModDescriptor.builder("a", "A").feature(feature("a", "x")).build());
        registry.registerMod(ModDescriptor.builder("b", "B").feature(feature("b", "x")).build());
        assertTrue(registry.unregisterMod("a"));
        assertFalse(registry.unregisterMod("a"));
        assertEquals(List.of("b:x"), registry.features().snapshot().stream().map(FeatureDescriptor::key).toList());
        registry.registerMod(ModDescriptor.builder("a", "A again").build());
    }

    @Test
    void modsAreSortedById() {
        ApiRegistry registry = new ApiRegistry();
        registry.registerMod(ModDescriptor.builder("zz", "Z").build());
        registry.registerMod(ModDescriptor.builder("aa", "A").build());
        assertEquals(List.of("aa", "zz"), registry.mods().stream().map(ModDescriptor::id).toList());
    }

    @Test
    void idsAreValidated() {
        assertThrows(IllegalArgumentException.class, () -> ApiRegistry.requireId("Bad Id", "modId"));
        assertEquals("ok-1", ApiRegistry.requireId("ok-1", "modId"));
    }
}
