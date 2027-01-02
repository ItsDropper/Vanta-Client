package name.vantaclient.client.gui;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.ReplayFeature;
import name.vantaclient.client.replay.ReplayExporter;
import name.vantaclient.client.replay.ReplayFiles;
import name.vantaclient.client.replay.ReplayHold;
import name.vantaclient.client.replay.ReplayPlayer;
import name.vantaclient.client.replay.ReplayProject;
import name.vantaclient.client.replay.ReplayRecorder;
import name.vantaclient.client.replay.ReplayTools;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;

/** Records a real world, edits it without leaving it, then edits, changes and exports it from the menu. */
@SuppressWarnings("UnstableApiUsage")
public final class VantaReplayGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        AtomicReference<BlockPos> placed = new AtomicReference<>();
        AtomicReference<ReplayFiles.Info> recording = new AtomicReference<>();
        context.runOnClient(client -> {
            DropperUtilsConfig.get().replayAutoRecord = false;
            ReplayFeature.INSTANCE.setEnabled(true);
        });
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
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
            // Crouching and standing again: the replay must stand up too.
            context.getInput().holdKey(options -> options.keyShift);
            context.waitTicks(20);
            context.getInput().releaseKey(options -> options.keyShift);
            context.waitTicks(20);
            context.runOnClient(client -> ReplayRecorder.get().mark("manual", "Test marker"));
            server.runCommand("tp @a ~3 ~ ~ 20 10");
            context.waitTicks(40);
            context.runOnClient(client -> ReplayRecorder.get().stopSession());
            context.waitTicks(20);

            context.runOnClient(client -> {
                var session = ReplayFiles.list(ReplayRecorder.root()).stream()
                        .filter(i -> i.complete() && i.ticks() >= 100).findFirst().orElseThrow();
                recording.set(session);
                ReplayPlayer.get().open(session);
                check(ReplayPlayer.get().active() && ReplayHold.active(), "replay did not open over the live world");
            });
            context.waitTicks(40);
            // The server carries on while the replay is open.
            server.runCommand("setblock " + at.getX() + " " + (at.getY() + 2) + " " + at.getZ()
                    + " minecraft:gold_block");
            context.waitTicks(20);
            context.runOnClient(client -> ReplayPlayer.get().exit());
            context.waitTicks(20);
            context.runOnClient(client -> {
                check(client.level != null && client.player != null && !ReplayHold.active(), "did not return");
                check(!client.player.isSpectator(), "came back as the replay viewer");
                check(client.level.getBlockState(at.above(2)).is(Blocks.GOLD_BLOCK),
                        "the server's change made during the replay was lost");
            });
        }
        context.waitTicks(20);

        context.runOnClient(client -> client.gui.setScreen(new ReplayLibraryScreen(client.gui.screen())));
        context.waitTicks(30);
        context.takeScreenshot("vanta-replay-library");
        context.runOnClient(client -> {
            ReplayPlayer.get().open(recording.get());
            check(ReplayPlayer.get().active(), "replay did not open from the menu");
        });
        context.waitFor(client -> client.level != null && client.gui.screen() == null, 600);
        BlockPos at = placed.get();

        context.runOnClient(client -> ReplayPlayer.get().seek(ReplayPlayer.get().length()));
        context.waitTicks(40);
        context.runOnClient(client -> {
            check(client.level.getBlockState(at).is(Blocks.DIAMOND_BLOCK), "the placed block is missing");
            check(ReplayPlayer.get().players().size() == 1, "the recorded player is missing");
            check(!ReplayPlayer.get().players().getFirst().isShiftKeyDown()
                    && !ReplayPlayer.get().players().getFirst().isCrouching(), "the player stayed crouched");
            check(client.player.isSpectator(), "the viewer is not a spectator");
        });
        context.takeScreenshot("vanta-replay-playback");

        // Change the scene: break the block, add a second player, then take the break back.
        context.runOnClient(client -> {
            ReplayPlayer player = ReplayPlayer.get();
            ReplayTools.use(Vec3.atCenterOf(at).add(0, 3, 0), new Vec3(0, -1, 0), ReplayTools.Tool.BREAK);
            check(client.level.getBlockState(at).isAir(), "breaking did nothing");
            ReplayTools.copyOf(player.players().getFirst().getUUID());
            ReplayTools.use(Vec3.atCenterOf(at.offset(-4, 0, 0)).add(0, 3, 0), new Vec3(0, -1, 0),
                    ReplayTools.Tool.PLAYER);
        });
        context.waitTicks(10);
        context.runOnClient(client -> {
            check(client.level.players().size() == 3, "expected viewer, recorded player and the added one");
            ReplayPlayer.get().undo();
            ReplayPlayer.get().undo();
        });
        context.waitTicks(40);
        context.runOnClient(client -> {
            check(client.level.getBlockState(at).is(Blocks.DIAMOND_BLOCK), "undo did not restore the block");
            check(client.level.players().size() == 2, "undo left the added player");
            ReplayPlayer.get().redo();
            ReplayPlayer.get().redo();
        });
        context.waitTicks(20);

        // Edit the video: three clips with their own speed and camera.
        context.runOnClient(client -> {
            ReplayPlayer player = ReplayPlayer.get();
            ReplayProject project = player.project();
            int length = player.length();
            check(project.split(length / 3.0), "split failed");
            check(project.split(length * 2 / 3.0), "second split failed");
            project.set(1, project.clips().get(1).speed(0.5f).camera(ReplayProject.Cam.ORBIT));
            project.set(2, project.clips().get(2).camera(ReplayProject.Cam.FOLLOW));
            player.jump(1, project.clips().get(1).in() + 10);
            client.gui.setScreen(new ReplayStudioScreen());
        });
        context.waitTicks(40);
        context.takeScreenshot("vanta-replay-studio");

        context.runOnClient(client -> {
            ReplayPlayer player = ReplayPlayer.get();
            ReplayProject project = player.project();
            // Keep the export short: about two seconds of video across two cameras.
            project.delete(0);
            project.trim(0, false, project.clips().get(0).in() + 10);
            project.trim(1, false, project.clips().get(1).in() + 20);
            player.jump(0, project.clips().getFirst().in());
            check(ReplayExporter.start(new ReplayExporter.Settings(0, 720, 30, false)), "export did not start");
        });
        context.waitTicks(5);
        context.takeScreenshot("vanta-replay-exporting");
        context.waitFor(client -> ReplayExporter.current() == null, 2400);
        context.runOnClient(client -> {
            var file = ReplayPlayer.get().lastExport();
            check(file != null && Files.isRegularFile(file), "no video was written");
            try {
                check(Files.size(file) > 10_000, "the video is empty");
            } catch (java.io.IOException failure) {
                throw new AssertionError(failure);
            }
            ReplayPlayer.get().exit();
            ReplayFeature.INSTANCE.setEnabled(false);
        });
        context.waitTicks(20);
    }

    private static void check(boolean condition, String problem) {
        if (!condition) throw new AssertionError(problem);
    }
}
