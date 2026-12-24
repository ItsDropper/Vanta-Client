package name.vantaclient.legacy;

import dev.xavier.stein.loader.api.Hud;
import dev.xavier.stein.loader.api.SteinMod;
import dev.xavier.stein.loader.api.event.AttackEntity;
import dev.xavier.stein.loader.api.event.ClientTick;
import dev.xavier.stein.loader.api.event.EntityHurt;
import dev.xavier.stein.loader.api.event.Events;
import dev.xavier.stein.loader.api.event.GameStarted;
import dev.xavier.stein.loader.api.event.WorldChanged;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.util.MathHelper;

/** Vanta's HUD elements for Minecraft 1.8.9. Each one is turned on in the Stein HUD editor. */
public final class VantaHud implements SteinMod {
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    private final long startedAt = System.nanoTime();
    private final ComboTracker combo = new ComboTracker();
    private double speed;

    public VantaHud() {
        Events.on(GameStarted.class, e -> register());
        Events.on(ClientTick.End.class, e -> tick());
        Events.on(AttackEntity.class, e -> combo.attack(e.target().getEntityId(), now()));
        Events.on(EntityHurt.class, e -> combo.hurt(
                e.entity().getEntityId(), e.entity() == Minecraft.getMinecraft().thePlayer, now()));
        Events.on(WorldChanged.class, e -> combo.reset());
    }

    private void register() {
        Hud.register(new TextElement("coords", "Vanta Coordinates", 0, this::coordinates));
        Hud.register(new TextElement("speed", "Vanta Speed", 1,
                preview -> String.format(Locale.ROOT, "%.1f b/s", preview ? 5.6 : speed)));
        Hud.register(new TextElement("clock", "Vanta Clock", 2,
                preview -> LocalTime.now().format(CLOCK)));
        Hud.register(new TextElement("session", "Vanta Session", 3, preview -> session()));
        Hud.register(new TextElement("combo", "Vanta Combo", 4, this::comboLine));
    }

    private void tick() {
        EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
        if (player == null) {
            speed = 0;
            return;
        }
        double blocksPerSecond = Math.hypot(player.posX - player.prevPosX, player.posZ - player.prevPosZ) * 20;
        speed += (blocksPerSecond - speed) * 0.35;
    }

    private String coordinates(boolean preview) {
        EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
        if (player == null) {
            return preview ? "XYZ 0 64 0" : null;
        }
        return "XYZ " + MathHelper.floor_double(player.posX) + " "
                + MathHelper.floor_double(player.posY) + " " + MathHelper.floor_double(player.posZ);
    }

    private String session() {
        long minutes = (System.nanoTime() - startedAt) / 60_000_000_000L;
        return String.format(Locale.ROOT, "Session %d:%02d", minutes / 60, minutes % 60);
    }

    private String comboLine(boolean preview) {
        int hits = preview ? 3 : combo.combo(now());
        return hits == 0 ? null : "Combo " + hits;
    }

    private static long now() {
        return System.nanoTime() / 1_000_000;
    }
}
