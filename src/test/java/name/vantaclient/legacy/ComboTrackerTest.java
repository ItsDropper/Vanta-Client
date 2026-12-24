package name.vantaclient.legacy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ComboTrackerTest {
    private final ComboTracker combo = new ComboTracker();

    private void hit(int id, long at) {
        combo.attack(id, at);
        combo.hurt(id, false, at + 50);
    }

    @Test
    void countsConfirmedHits() {
        hit(7, 10_000);
        hit(7, 10_600);
        assertEquals(2, combo.combo(10_700));
    }

    @Test
    void ignoresUnconfirmedLateOrDuplicateDamage() {
        combo.attack(7, 10_000);
        combo.hurt(8, false, 10_010);
        combo.hurt(7, false, 10_600);
        assertEquals(0, combo.combo(10_600));
        hit(7, 11_000);
        combo.hurt(7, false, 11_100);
        assertEquals(1, combo.combo(11_100));
    }

    @Test
    void resetsWhenHitOrIdle() {
        hit(7, 10_000);
        combo.hurt(1, true, 10_100);
        assertEquals(0, combo.combo(10_100));
        hit(7, 11_000);
        assertEquals(0, combo.combo(13_100));
        hit(7, 14_000);
        assertEquals(1, combo.combo(14_050));
    }
}
