package name.vantaclient.api.feature;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import name.vantaclient.api.setting.SettingDefinition;
import org.junit.jupiter.api.Test;

class SettingDefinitionTest {
    @Test
    void integerBoundsAreEnforced() {
        AtomicInteger store = new AtomicInteger(5);
        SettingDefinition<Integer> s = SettingDefinition.integer("n", "N", "", 5, 1, 10, store::get, store::set);
        s.set(10);
        assertEquals(10, store.get());
        assertThrows(IllegalArgumentException.class, () -> s.set(11));
        assertThrows(IllegalArgumentException.class, () -> s.set(0));
        store.set(99);
        assertEquals(5, s.value(), "out-of-range stored values fall back to the default");
    }

    @Test
    void resetAndModified() {
        AtomicInteger store = new AtomicInteger(7);
        SettingDefinition<Integer> s = SettingDefinition.integer("n", "N", "", 5, 1, 10, store::get, store::set);
        assertTrue(s.isModified());
        s.reset();
        assertEquals(5, store.get());
        assertFalse(s.isModified());
    }

    @Test
    void choiceAcceptsOnlyListedOptions() {
        AtomicReference<String> store = new AtomicReference<>("A");
        SettingDefinition<String> s = SettingDefinition.choice("c", "C", "", List.of("A", "B"), "A",
                store::get, store::set);
        s.set("B");
        assertEquals("B", store.get());
        assertThrows(IllegalArgumentException.class, () -> s.set("Z"));
        assertThrows(IllegalArgumentException.class,
                () -> SettingDefinition.choice("c", "C", "", List.of(), "A", () -> "A", v -> {}));
    }

    @Test
    void decimalRejectsNaN() {
        SettingDefinition<Double> s = SettingDefinition.decimal("d", "D", "", 1, 0, 2, () -> 1.0, v -> {});
        assertThrows(IllegalArgumentException.class, () -> s.set(Double.NaN));
    }

    @Test
    void visibilityAndAdvancedAreCopiedNotMutated() {
        SettingDefinition<Boolean> base = SettingDefinition.bool("b", "B", "", false, () -> false, v -> {});
        SettingDefinition<Boolean> hidden = base.advanced().visibleWhen(() -> false).keywords("k");
        assertTrue(base.isVisible());
        assertFalse(base.isAdvanced());
        assertFalse(hidden.isVisible());
        assertTrue(hidden.isAdvanced());
        assertEquals(List.of("k"), hidden.keywords());
        SettingDefinition<Boolean> throwing = base.visibleWhen(() -> { throw new IllegalStateException(); });
        assertTrue(throwing.isVisible());
    }
}
