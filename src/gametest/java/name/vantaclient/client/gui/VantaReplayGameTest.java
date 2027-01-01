package name.vantaclient.client.gui;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.ReplayFeature;
import name.vantaclient.client.replay.ReplayFiles;
import name.vantaclient.client.replay.ReplayPlayer;
import name.vantaclient.client.replay.ReplayRecorder;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;

import java.util.concurrent.atomic.AtomicReference;

/** Records a real world, leaves it, and plays the recording back. */
@SuppressWarnings("UnstableApiUsage")
public final class VantaReplayGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        AtomicReference<BlockPos> placed = new AtomicReference<>();
        context.runOnClient(client -> {
            DropperUtilsConfig.get().replayAutoRecord = false;
            ReplayFeature.INSTANCE.setEnabled(true);
        });
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            var server = world.getServer();
            server.runCommand("time set noon");
            server.runCommand("tp @a ~ ~ ~ 0 10");
            context.waitTicks(20);
            context.runOnClient(client -> {
                ReplayRecorder.get().startSession();
                check(ReplayRecorder.get().recording(), "recording did not start");
                placed.set(client.player.blockPosition().offset(2, 0, 4));
            });
            context.waitTicks(20);
            BlockPos at = placed.get();
            server.runCommand("setblock " + at.getX() + " " + at.getY() + " " + at.getZ() + " minecraft:diamond_block");
            server.runCommand("execute at @a run summon minecraft:armor_stand ^ ^ ^4");
            server.runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
            context.waitTicks(20);
            context.runOnClient(client -> ReplayRecorder.get().mark("manual", "Test marker"));
            server.runCommand("tp @a ~3 ~ ~ 20 10");
            context.waitTicks(40);
            context.runOnClient(client -> ReplayRecorder.get().saveClip(30));
            context.waitTicks(10);
            context.runOnClient(client -> ReplayRecorder.get().stopSession());
        }
        context.waitTicks(20);

        context.runOnClient(client -> client.setScreen(new ReplayLibraryScreen(client.screen)));
        context.waitTicks(30);
        context.takeScreenshot("vanta-replay-library");
        context.runOnClient(client -> {
            var saved = ReplayFiles.list(ReplayRecorder.root());
            check(saved.size() >= 2, "expected a recording and a clip, found " + saved.size());
            var session = saved.stream().filter(i -> !i.name().startsWith("Clip")).findFirst().orElseThrow();
            check(session.complete() && session.ticks() >= 80, "recording is incomplete: " + session);
            ReplayPlayer.get().open(session);
            check(ReplayPlayer.get().active(), "replay did not open");
        });
        context.waitFor(client -> client.level != null && client.screen == null, 600);
        context.runOnClient(client -> {
            ReplayPlayer.get().setPaused(true);
            ReplayPlayer.get().seek(ReplayPlayer.get().length());
        });
        context.waitTicks(40);
        context.runOnClient(client -> {
            check(client.level.getBlockState(placed.get()).is(Blocks.DIAMOND_BLOCK), "the placed block is missing");
            check(ReplayPlayer.get().players().size() == 1, "the recorded player is missing");
            boolean stand = false;
            for (var entity : client.level.entitiesForRendering()) stand |= entity instanceof ArmorStand;
            check(stand, "the summoned entity is missing");
            check(client.player.isSpectator(), "the viewer is not a spectator");
        });
        context.takeScreenshot("vanta-replay-playback");
        context.runOnClient(client -> check(client.player.isSpectator(), "the viewer left spectator mode"));

        // Going back rebuilds the world; the block must not be there yet.
        context.runOnClient(client -> ReplayPlayer.get().seek(5));
        context.waitTicks(60);
        context.runOnClient(client -> {
            check(!client.level.getBlockState(placed.get()).is(Blocks.DIAMOND_BLOCK), "seeking back kept the block");
            ReplayPlayer.get().addKey();
            ReplayPlayer.get().seek(ReplayPlayer.get().length() / 2);
            client.player.snapTo(client.player.getX() + 4, client.player.getY() + 2, client.player.getZ());
        });
        context.waitTicks(10);
        context.runOnClient(client -> {
            ReplayPlayer.get().addKey();
            client.setScreen(new ReplayStudioScreen());
        });
        context.waitTicks(20);
        context.takeScreenshot("vanta-replay-studio");

        context.runOnClient(client -> {
            ReplayPlayer.get().view(ReplayPlayer.get().players().get(0));
        });
        context.waitTicks(10);
        context.takeScreenshot("vanta-replay-first-person");

        context.runOnClient(client -> {
            ReplayPlayer.get().exit();
            ReplayFeature.INSTANCE.setEnabled(false);
        });
        context.waitTicks(20);
    }

    private static void check(boolean condition, String problem) {
        if (!condition) throw new AssertionError(problem);
    }
}
