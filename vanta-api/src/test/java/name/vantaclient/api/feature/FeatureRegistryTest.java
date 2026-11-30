package name.vantaclient.api.feature;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import org.junit.jupiter.api.Test;

class FeatureRegistryTest {
    private static FeatureDescriptor feature(String owner, String id, String name) {
        return FeatureDescriptor.builder(owner, id, name).category("Visual").build();
    }

    @Test
    void duplicateKeysAreRejectedAndFirstWins() {
        FeatureRegistry registry = new FeatureRegistry();
        registry.register(feature("a", "zoom", "Zoom"));
        assertThrows(IllegalArgumentException.class, () -> registry.register(feature("a", "zoom", "Other")));
        assertEquals("Zoom", registry.find("a", "zoom").name());
        assertEquals(1, registry.diagnostics().size());
    }

    @Test
    void sameFeatureIdInDifferentModsIsAllowed() {
        FeatureRegistry registry = new FeatureRegistry();
        registry.register(feature("a", "zoom", "Zoom"));
        registry.register(feature("b", "zoom", "Zoom"));
        assertEquals(2, registry.snapshot().size());
    }

    @Test
    void registerAllIsAtomicAndChecksOwnership() {
        FeatureRegistry registry = new FeatureRegistry();
        registry.register(feature("a", "one", "One"));
        assertThrows(IllegalArgumentException.class, () -> registry.registerAll("a",
                List.of(feature("a", "two", "Two"), feature("a", "one", "Dup"))));
        assertEquals(1, registry.snapshot().size());
        assertThrows(IllegalArgumentException.class,
                () -> registry.registerAll("a", List.of(feature("b", "x", "X"))));
        assertEquals(1, registry.snapshot().size());
    }

    @Test
    void snapshotIsImmutableAndOrdered() {
        FeatureRegistry registry = new FeatureRegistry();
        registry.register(feature("b", "z", "Zed"));
        registry.register(feature("a", "y", "Why"));
        registry.register(feature("a", "x", "Ex"));
        List<FeatureDescriptor> snap = registry.snapshot();
        assertEquals(List.of("a:x", "a:y", "b:z"), snap.stream().map(FeatureDescriptor::key).toList());
        assertThrows(UnsupportedOperationException.class, () -> snap.add(feature("c", "q", "Q")));
        registry.register(feature("c", "q", "Q"));
        assertEquals(3, snap.size());
        assertEquals(4, registry.snapshot().size());
    }

    @Test
    void unregisterRemovesAndBumpsRevision() {
        FeatureRegistry registry = new FeatureRegistry();
        registry.register(feature("a", "one", "One"));
        registry.register(feature("a", "two", "Two"));
        registry.register(feature("b", "one", "One"));
        long before = registry.revision();
        assertTrue(registry.unregister("a", "one"));
        assertFalse(registry.unregister("a", "one"));
        assertEquals(2, registry.unregisterAll("a") + registry.unregisterAll("zzz") + 1);
        assertTrue(registry.revision() > before);
        assertEquals(List.of("b:one"), registry.snapshot().stream().map(FeatureDescriptor::key).toList());
    }

    @Test
    void listenersRunAfterPublishAndFailuresAreIsolated() {
        FeatureRegistry registry = new FeatureRegistry();
        AtomicInteger seen = new AtomicInteger(-1);
        registry.addListener(r -> { throw new IllegalStateException("boom"); });
        registry.addListener(r -> seen.set(r.snapshot().size()));
        registry.register(feature("a", "one", "One"));
        assertEquals(1, seen.get());
    }

    @Test
    void searchMatchesNameKeywordsAndSettings() {
        FeatureRegistry registry = new FeatureRegistry();
        registry.register(FeatureDescriptor.builder("a", "zoom", "Zoom").category("Visual")
                .keywords("magnify").build());
        registry.register(FeatureDescriptor.builder("a", "bright", "Fullbright").category("Visual")
                .setting(SettingDefinition.decimal("gamma", "Gamma level", "", 1, 0, 2, () -> 1.0, v -> {}))
                .build());
        registry.register(FeatureDescriptor.builder("a", "fps", "FPS").category("HUD").build());
        assertEquals(List.of("a:zoom"), registry.search("MAGNIFY", null).stream().map(FeatureDescriptor::key).toList());
        assertEquals(List.of("a:bright"), registry.search("gamma", null).stream().map(FeatureDescriptor::key).toList());
        assertEquals(List.of("a:fps"), registry.search("", "hud").stream().map(FeatureDescriptor::key).toList());
        assertEquals(List.of("HUD", "Visual"), registry.categories());
    }

    @Test
    void togglePersistsThroughSetter() {
        AtomicBoolean state = new AtomicBoolean();
        FeatureDescriptor f = FeatureDescriptor.builder("a", "t", "T")
                .toggle(state::get, state::set).build();
        assertTrue(f.hasToggle());
        f.setEnabled(true);
        assertTrue(state.get());
        assertTrue(f.isEnabled());
        assertThrows(IllegalStateException.class, () -> feature("a", "n", "N").setEnabled(true));
    }

    @Test
    void togglePartsMustComeTogether() {
        assertThrows(NullPointerException.class,
                () -> FeatureDescriptor.builder("a", "t", "T").toggle(null, v -> {}));
    }

    @Test
    void duplicateSettingIdsAcrossGroupsAreRejected() {
        SettingDefinition<Boolean> one = SettingDefinition.bool("x", "X", "", false, () -> false, v -> {});
        SettingGroup group = SettingGroup.builder("g", "Group").setting(one).build();
        assertThrows(IllegalArgumentException.class,
                () -> FeatureDescriptor.builder("a", "f", "F").setting(one).group(group).build());
    }

    @Test
    void invalidIdsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> feature("A", "x", "X"));
        assertThrows(IllegalArgumentException.class, () -> feature("a", "bad id", "X"));
        assertThrows(IllegalArgumentException.class, () -> feature("a", "x", " "));
    }

    @Test
    void modDescriptorRejectsForeignAndDuplicateFeatures() {
        assertThrows(IllegalArgumentException.class, () -> ModDescriptor.builder("a", "A")
                .feature(feature("b", "x", "X")).build());
        assertThrows(IllegalArgumentException.class, () -> ModDescriptor.builder("a", "A")
                .feature(feature("a", "x", "X")).feature(feature("a", "x", "Y")).build());
        assertEquals(1, ModDescriptor.builder("a", "A").feature(feature("a", "x", "X")).build().features().size());
    }

    @Test
    void componentReferencesAreValidatedAndImmutable() {
        FeatureDescriptor f = FeatureDescriptor.builder("a", "x", "X").component("chart").component("legend").build();
        assertEquals(List.of("chart", "legend"), f.components());
        assertThrows(UnsupportedOperationException.class, () -> f.components().add("y"));
        assertThrows(IllegalArgumentException.class, () -> FeatureDescriptor.builder("a", "x", "X").component("Bad Id"));
    }
}
