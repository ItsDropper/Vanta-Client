package name.vantaclient.client.replay;

import name.vantaclient.client.gui.VantaNotificationManager;
import name.vantaclient.mixin.BossOverlayAccessor;
import name.vantaclient.mixin.MinecraftLevelInvoker;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.game.ClientboundStartConfigurationPacket;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps the player on their server while a replay is open. The connection stays up and answered, what
 * the server sends is set aside in order, and on return the live world is put back and caught up.
 */
public final class ReplayHold {
    private static final int LIMIT = 200_000;

    private static Connection connection;
    private static ClientPacketListener listener;
    private static ClientLevel level;
    private static LocalPlayer player;
    private static MultiPlayerGameMode gameMode;
    private static ChatComponent.State chat;
    private static Map<UUID, LerpingBossEvent> bosses;
    private static CameraType camera;
    private static final ArrayDeque<Packet<?>> QUEUE = new ArrayDeque<>();
    private static boolean leave;

    private ReplayHold() {}

    public static boolean active() {
        return listener != null;
    }

    /** True once the server needs the live world back now (it is moving us, or too much has piled up). */
    public static boolean mustReturn() {
        return active() && (leave || !connection.isConnected());
    }

    /** Called for every queued packet about to be handled; true means it was set aside. */
    @SuppressWarnings("unchecked")
    public static boolean intercept(Packet<?> packet, PacketListener to) {
        if (listener == null || to != listener || !Minecraft.getInstance().isSameThread()) return false;
        // Answered by the game itself, and holding it would time the player out.
        if (packet instanceof ClientboundKeepAlivePacket) return false;
        if (packet instanceof ClientboundPingPacket ping) {
            connection.send(new ServerboundPongPacket(ping.getId()));
            return true;
        }
        if (packet instanceof ClientboundStartConfigurationPacket) leave = true;
        QUEUE.add(packet);
        if (QUEUE.size() > LIMIT) leave = true;
        return true;
    }

    /** Sets the live world aside. False when now is not a safe moment. */
    public static boolean enter() {
        Minecraft client = Minecraft.getInstance();
        if (active() || client.level == null || client.player == null) return false;
        if (!client.player.onGround() && !client.player.getAbilities().flying && !client.player.isPassenger()
                && !client.player.isInWater()) {
            VantaNotificationManager.warning("Vanta Replay", "Stand still on the ground first");
            return false;
        }
        connection = client.player.connection.getConnection();
        listener = client.player.connection;
        level = client.level;
        player = client.player;
        gameMode = client.gameMode;
        chat = client.gui.hud.getChat().storeState();
        bosses = new LinkedHashMap<>(((BossOverlayAccessor) client.gui.hud.getBossOverlay()).vanta$events());
        camera = client.options.getCameraType();
        leave = false;
        QUEUE.clear();
        ((BossOverlayAccessor) client.gui.hud.getBossOverlay()).vanta$events().clear();
        client.options.setCameraType(CameraType.FIRST_PERSON);
        client.gameMode = null;
        client.level = null;
        client.player = null;
        return true;
    }

    @SuppressWarnings("unchecked")
    public static void resume() {
        if (!active()) return;
        Minecraft client = Minecraft.getInstance();
        client.gameRenderer.resetData();
        client.level = level;
        client.player = player;
        client.gameMode = gameMode;
        ((MinecraftLevelInvoker) client).vanta$updateLevelInEngines(level);
        client.setCameraEntity(player);
        client.options.setCameraType(camera);
        client.gui.hud.getChat().restoreState(chat);
        var events = ((BossOverlayAccessor) client.gui.hud.getBossOverlay()).vanta$events();
        events.clear();
        events.putAll(bosses);
        client.gui.setScreen(null);

        ClientPacketListener to = listener;
        Connection line = connection;
        listener = null;
        connection = null;
        level = null;
        player = null;
        gameMode = null;
        chat = null;
        bosses = null;
        while (!QUEUE.isEmpty()) {
            Packet<?> packet = QUEUE.poll();
            try {
                ((Packet<PacketListener>) packet).handle(to);
            } catch (RuntimeException failure) {
                System.err.println("[Vanta Replay] Could not apply a held packet: " + failure);
            }
        }
        if (!line.isConnected()) line.handleDisconnection();
    }
}
