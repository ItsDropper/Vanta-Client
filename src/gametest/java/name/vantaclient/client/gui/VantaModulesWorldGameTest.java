package name.vantaclient.client.gui;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.BlockHighlightFeature;
import com.mojang.blaze3d.platform.NativeImage;
import name.vantaclient.client.feature.CrosshairFeature;
import name.vantaclient.client.feature.CustomSkyFeature;
import name.vantaclient.client.render.CustomSky;
import name.vantaclient.client.feature.Feature;
import name.vantaclient.client.feature.HitboxFeature;
import name.vantaclient.client.feature.LowShieldFeature;
import name.vantaclient.client.feature.MotionBlurFeature;
import name.vantaclient.client.feature.TntTimerFeature;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Photographs the in-world modules in a real world, each with its module switched on. */
@SuppressWarnings("UnstableApiUsage")
public final class VantaModulesWorldGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            var server = world.getServer();
            server.runCommand("time set noon");
            server.runCommand("item replace entity @a weapon.offhand with minecraft:shield");
            server.runCommand("tp @a ~ ~ ~ 0 0");
            context.waitTicks(30);
            context.takeScreenshot("vanta-world-shield-off");
            enable(context, LowShieldFeature.INSTANCE);
            context.waitTicks(10);
            context.takeScreenshot("vanta-world-shield-low");

            server.runCommand("execute at @a run summon minecraft:armor_stand ^ ^ ^4");
            server.runCommand("execute at @a run summon minecraft:tnt ^-2 ^1 ^5 {fuse:600,NoGravity:1b}");
            enable(context, HitboxFeature.INSTANCE);
            enable(context, TntTimerFeature.INSTANCE);
            enable(context, CrosshairFeature.INSTANCE);
            context.waitTicks(20);
            context.takeScreenshot("vanta-world-hitbox-tnt-crosshair");

            server.runCommand("tp @a ~ ~ ~ 0 55");
            enable(context, BlockHighlightFeature.INSTANCE);
            context.waitTicks(20);
            context.takeScreenshot("vanta-world-block-highlight");

            context.runOnClient(client -> {
                try (NativeImage image = new NativeImage(512, 256, false)) {
                    for (int y = 0; y < 256; y++) {
                        for (int x = 0; x < 512; x++) {
                            image.setPixel(x, y, (x / 32 + y / 32) % 2 == 0 ? 0xFFB03060 : 0xFFF0C040);
                        }
                    }
                    image.writeToFile(CustomSky.folder().resolve("ui-test.png"));
                } catch (java.io.IOException failure) {
                    throw new java.io.UncheckedIOException(failure);
                }
                DropperUtilsConfig.get().skyFile = "ui-test.png";
                CustomSkyFeature.INSTANCE.setEnabled(true);
            });
            server.runCommand("tp @a ~ ~ ~ 0 -25");
            context.waitFor(client -> CustomSky.status() == CustomSky.Status.READY, 600);
            context.waitTicks(20);
            context.takeScreenshot("vanta-world-custom-sky");
            context.runOnClient(client -> CustomSkyFeature.INSTANCE.setEnabled(false));
            server.runCommand("tp @a ~ ~ ~ 0 55");

            enable(context, MotionBlurFeature.INSTANCE);
            context.runOnClient(client -> DropperUtilsConfig.get().motionBlurAmount = 100);
            server.runCommand("tp @a ~ ~ ~ 0 10");
            context.waitTicks(20);
            context.takeScreenshot("vanta-world-blur-still");

            context.runOnClient(client -> {
                for (Feature feature : new Feature[] {LowShieldFeature.INSTANCE, HitboxFeature.INSTANCE,
                        TntTimerFeature.INSTANCE, CrosshairFeature.INSTANCE, BlockHighlightFeature.INSTANCE,
                        MotionBlurFeature.INSTANCE}) {
                    feature.setEnabled(false);
                }
                DropperUtilsConfig.get().motionBlurAmount = 35;
            });
        }
    }

    private static void enable(ClientGameTestContext context, Feature feature) {
        context.runOnClient(client -> feature.setEnabled(true));
    }
}
