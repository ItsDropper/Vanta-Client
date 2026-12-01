package name.vantaclient.api.hud;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import org.junit.jupiter.api.Test;

class HudRegistryTest {
    private static VantaHudElement element(String id, String name) {
        return new VantaHudElement() {
            @Override public String id() { return id; }
            @Override public String displayName() { return name; }
            @Override public int getWidth() { return 10; }
            @Override public int getHeight() { return 10; }
            @Override public void render(GuiGraphics graphics) {}
        };
    }

    @Test
    void duplicatesAreRejectedPerMod() {
        HudRegistry registry = new HudRegistry();
        registry.register("a", element("fps", "FPS"));
        assertThrows(IllegalArgumentException.class, () -> registry.register("a", element("fps", "Other")));
        registry.register("b", element("fps", "FPS"));
        assertEquals(2, registry.snapshot().size());
    }

    @Test
    void snapshotIsOrderedAndRevisionTracksChanges() {
        HudRegistry registry = new HudRegistry();
        long start = registry.revision();
        registry.register("b", element("x", "X"));
        registry.register("a", element("z", "Z"));
        registry.register("a", element("y", "Y"));
        assertEquals(List.of("a:y", "a:z", "b:x"),
                registry.snapshot().stream().map(h -> h.modId() + ":" + h.element().id()).toList());
        assertEquals(start + 3, registry.revision());
        registry.unregister("a", "y");
        registry.unregister("a", "y");
        assertEquals(start + 4, registry.revision());
        registry.unregisterAll("b");
        assertEquals(List.of("a:z"),
                registry.snapshot().stream().map(h -> h.modId() + ":" + h.element().id()).toList());
    }

    @Test
    void invalidInputIsRejected() {
        HudRegistry registry = new HudRegistry();
        assertThrows(IllegalArgumentException.class, () -> registry.register("Bad Mod", element("x", "X")));
        assertThrows(IllegalArgumentException.class, () -> registry.register("a", element("x", " ")));
        assertThrows(NullPointerException.class, () -> registry.register("a", null));
    }
}
