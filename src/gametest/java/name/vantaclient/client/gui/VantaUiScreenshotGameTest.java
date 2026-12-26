package name.vantaclient.client.gui;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import name.vantaclient.client.hudeditor.HudEditorScreen;
import name.vantaclient.client.hud.HudBackgroundRenderer;
import name.vantaclient.client.hud.VanillaHudElement;
import name.vantaclient.client.hud.PotionEffectsHudElement;
import name.vantaclient.client.hud.TotemCounterHudElement;
import name.vantaclient.client.hud.ArmorHudElement;
import name.vantaclient.client.hud.ClickRateTracker;
import name.vantaclient.client.hud.PingHudElement;
import name.vantaclient.client.feature.HudEditorFeature;
import name.vantaclient.client.feature.GroundFireHeightFeature;
import name.vantaclient.client.hudeditor.HudElement;
import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.hudeditor.HudManager;
import name.vantaclient.client.hudeditor.HudSettingsPanel;
import name.vantaclient.client.integration.ExperimentalModHotLoader;
import name.vantaclient.client.integration.ModrinthBrowserService;
import name.vantaclient.client.gui.framework.VantaUiNode;
import name.vantaclient.client.gui.framework.VantaState;
import name.vantaclient.client.gui.framework.VantaLayoutConstraints;
import name.vantaclient.client.gui.compose.interaction.VantaInteractionController;
import name.vantaclient.client.gui.compose.interaction.VantaFocusController;
import name.vantaclient.client.gui.compose.interaction.VantaPointerCapture;
import name.vantaclient.client.gui.framework.VantaUiMotion;
import name.vantaclient.client.gui.compose.VantaCompose;
import name.vantaclient.client.gui.compose.theme.VantaTheme;
import name.vantaclient.client.integration.VantaLanHostingService;
import name.vantaclient.client.integration.net.LoopbackTcpBridge;
import name.vantaclient.client.integration.net.VantaRelayClient;
import name.vantaclient.client.integration.net.VantaRemoteSessionManager;
import name.vantaclient.client.gui.framework.VantaUiRuntime;
import name.vantaclient.client.gui.lobby.VantaLobbyCamera;
import name.vantaclient.client.gui.lobby.VantaLobbyScene;
import name.vantaclient.client.gui.lobby.VantaLobbyWorld;
import name.vantaclient.client.render.LobbyGradeRenderer;
import name.vantaclient.client.init.Keybinds;
import name.vantaclient.client.feature.ChatTimestampsFeature;
import name.vantaclient.client.feature.ChatToolsFeature;
import name.vantaclient.client.feature.ProfileManager;
import name.vantaclient.client.util.ChatLog;
import name.vantaclient.client.util.FpsAdvisor;
import name.vantaclient.client.util.MemoryAdvisor;
import name.vantaclient.client.util.PlayTime;
import name.vantaclient.client.util.ServerFolders;
import name.vantaclient.client.gui.menu.MenuText;
import name.vantaclient.client.gui.menu.MenuTheme;
import net.minecraft.client.Options;
import name.vantaclient.client.init.FeatureKeybinds;
import name.vantaclient.client.util.AdaptiveEntityDistanceController;
import name.vantaclient.client.util.FarTerrainLodMath;
import name.vantaclient.client.util.FarTerrainMaterial;
import name.vantaclient.client.util.FarTerrainVegetation;
import name.vantaclient.client.feature.FeatureRegistry;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Arrays;

/**
 * Launches the actual Minecraft client and captures the live Vanta settings workspace.
 *
 * These tests do not create a world, connect to a server, or require an
 * authenticated Minecraft account. They only exercise the client Screen.
 */
@SuppressWarnings("UnstableApiUsage")
public final class VantaUiScreenshotGameTest implements FabricClientGameTest {
    private static final int PAGE_MODS_GRID = 0;
    private static final int PAGE_MODS_LIST = 1;
    private static final int PAGE_PROFILES = 2;
    private static final int PAGE_KEYBINDS = 3;
    private static final int PAGE_THEMES = 4;
    private static final int PAGE_PREFERENCES = 5;
    private static final int PAGE_MOD_SETTINGS = 6;
    private static final int PAGE_MODS_FILTERED = 7;

    @Override
    public void runTest(ClientGameTestContext context) {
        context.restoreDefaultGameOptions();
        context.runOnClient(client -> {
            GroundFireHeightFeature.INSTANCE.setEnabled(true);
            GroundFireHeightFeature.setHeightScale(0.5f);
            // The first-launch narrator card only appears in the one capture that asks for it.
            VantaClientPreferences.get().narratorPrompted = true;
            VantaClientPreferences.get().tourSeen = true;
            VantaClientPreferences.get().setupDone = true;
        });
        verifyRelayEndpointValidation(context);
        verifyGroundFireHeightTransform(context);
        verifyLobbyCamera(context);
        verifyFocusController(context);
        verifyPointerCapture(context);
        verifyComposeStateAndConstraints();
        verifyInteractionCoordinator();
        verifyScrollbarThumbDragging(context);
        verifyDropdownPopupOverlay(context);
        verifyConnectedHudBackgrounds(context);
        verifyHudHitboxGeometry(context);
        verifyHudVisibilitySnapshot(context);
        verifyPotionHudSnapshotPolicy(context);
        verifyTotemCounterSnapshotPolicy(context);
        verifyArmorHudSnapshotPolicy(context);
        verifyClickRateSnapshot(context);
        verifyPingHudSnapshotPolicy(context);
        verifyHudDimensionMeasurementCache(context);
        verifyKeybindCaptureLifecycle(context);
        verifyChatTimestampDecoration(context);
        verifyChatTools(context);
        verifyMemoryAdvisor(context);
        verifyServerFolders(context);
        verifyPresenceIconStyle();
        verifyPlayTime(context);
        verifyFpsAdvisor(context);
        verifyFullbrightPersistence(context);
        verifyProfileCycling(context);
        verifyAdaptiveEntityDistancePolicy(context);
        verifyFarTerrainPlanningMath(context);
        verifyGlassSurfaceSystem();
        verifyUiMotion(context);
        verifyResponsiveUiViewport(context);
        verifyProgressComponent(context);
        verifyWorldShareStateWithoutWorld(context);
        verifyLoopbackTcpBridge(context);

        VantaSettingsScreen screen = context.computeOnClient(
                client -> new VantaSettingsScreen(null));

        configureViewport(context, 1280, 720, 1);
        context.setScreen(() -> screen);
        context.waitForScreen(VantaSettingsScreen.class);
        captureTitleScreen(context, screen, "1280x720-gui1");
        capturePages(context, screen, "1280x720-gui1");
        captureHudEditor(context, screen, "1280x720-gui1");
        captureChatSearch(context, "1280x720-gui1");
        captureSetupWizard(context, "1280x720-gui1");
        captureServerFolders(context, "1280x720-gui1");

        configureViewport(context, 1280, 720, 2);
        captureTitleScreen(context, screen, "1280x720-gui2");
        capturePages(context, screen, "1280x720-gui2");
        captureHudEditor(context, screen, "1280x720-gui2");

        configureViewport(context, 960, 540, 1);
        captureTitleScreen(context, screen, "960x540-gui1");
        capturePages(context, screen, "960x540-gui1");
        captureHudEditor(context, screen, "960x540-gui1");

        configureViewport(context, 960, 540, 2);
        captureTitleScreen(context, screen, "960x540-gui2");
        capturePages(context, screen, "960x540-gui2");
        captureHudEditor(context, screen, "960x540-gui2");

        // Full-HD window dimensions keep the effective viewport representative:
        // GUI scale 3 => 640×360; GUI scale 4 => 480×270.
        configureViewport(context, 1920, 1080, 3);
        captureTitleScreen(context, screen, "1920x1080-gui3");
        capturePages(context, screen, "1920x1080-gui3");
        captureHudEditor(context, screen, "1920x1080-gui3");

        configureViewport(context, 1920, 1080, 4);
        captureTitleScreen(context, screen, "1920x1080-gui4");
        capturePages(context, screen, "1920x1080-gui4");
        captureHudEditor(context, screen, "1920x1080-gui4");

        configureViewport(context, 1280, 720, 1);
        captureModrinthBrowser(context, screen, "1280x720-gui1");
        configureViewport(context, 960, 540, 2);
        captureModrinthBrowser(context, screen, "960x540-gui2");
        configureViewport(context, 1920, 1080, 3);
        captureModrinthBrowser(context, screen, "1920x1080-gui3");
        configureViewport(context, 1920, 1080, 4);
        captureModrinthBrowser(context, screen, "1920x1080-gui4");

        configureViewport(context, 1280, 720, 1);
        captureIntegrationsLibrary(context, screen, "1280x720-gui1");
        captureBondiesIntegrationSettings(context, screen, "1280x720-gui1");
        captureBondiesHudEditor(context, screen, "1280x720-gui1");
        configureViewport(context, 960, 540, 2);
        captureIntegrationsLibrary(context, screen, "960x540-gui2");
        configureViewport(context, 1920, 1080, 3);
        captureIntegrationsLibrary(context, screen, "1920x1080-gui3");
        captureNanoVgSpike(context);
        captureBlazeParity(context, screen);
        configureViewport(context, 1920, 1080, 4);
        captureIntegrationsLibrary(context, screen, "1920x1080-gui4");

        configureViewport(context, 1280, 720, 1);
        captureWorldShareScreen(context, screen, "1280x720-gui1");
        configureViewport(context, 960, 540, 2);
        captureWorldShareScreen(context, screen, "960x540-gui2");
        configureViewport(context, 1920, 1080, 3);
        captureWorldShareScreen(context, screen, "1920x1080-gui3");
        configureViewport(context, 1920, 1080, 4);
        captureWorldShareScreen(context, screen, "1920x1080-gui4");

        // Vanta's replacements for vanilla multiplayer and world selection.
        context.runOnClient(client -> {
            net.minecraft.client.multiplayer.ServerList list = new net.minecraft.client.multiplayer.ServerList(client);
            list.load();
            if (list.size() == 0) {
                list.add(new net.minecraft.client.multiplayer.ServerData("Vanta Test Server", "play.example.net",
                        net.minecraft.client.multiplayer.ServerData.Type.OTHER), false);
                list.add(new net.minecraft.client.multiplayer.ServerData("Creative Plots", "plots.example.org:25566",
                        net.minecraft.client.multiplayer.ServerData.Type.OTHER), false);
                list.save();
            }
        });
        configureViewport(context, 1280, 720, 1);
        captureReplacementScreen(context, "vanta-servers-1280x720-gui1", false);
        captureReplacementScreen(context, "vanta-servers-add-1280x720-gui1", true);
        captureWorldsScreen(context, "vanta-worlds-1280x720-gui1");
        net.minecraft.client.gui.screens.options.OptionsScreen options = context.computeOnClient(
                client -> new net.minecraft.client.gui.screens.options.OptionsScreen(client.screen, client.options));
        context.setScreen(() -> options);
        context.waitForScreen(net.minecraft.client.gui.screens.options.OptionsScreen.class);
        context.waitTicks(10);
        assertScreenshot(context.takeScreenshot("vanta-options-1280x720-gui1"));
        captureSettingsScreen(context, "sound");
        captureSettingsScreen(context, "chat");
        captureSettingsScreen(context, "accessibility");
        captureSettingsScreen(context, "mouse");
        captureSettingsScreen(context, "skin");
        captureSettingsScreen(context, "video");
        captureSettingsScreen(context, "stats");
        configureViewport(context, 1920, 1080, 3);
        captureReplacementScreen(context, "vanta-servers-1920x1080-gui3", false);
        captureWorldsScreen(context, "vanta-worlds-1920x1080-gui3");

        // One light-scheme capture: the title screen exercises the scrims, cards, text and ambience.
        configureViewport(context, 1280, 720, 1);
        context.runOnClient(client -> {
            VantaClientPreferences.get().lightMode = true;
            VantaClientPreferences.get().narratorPrompted = false;
        });
        try {
            captureTitleScreen(context, screen, "1280x720-gui1-light");
        } finally {
            context.runOnClient(client -> {
                VantaClientPreferences.get().lightMode = false;
                VantaClientPreferences.get().narratorPrompted = true;
            });
        }

        // Guided tour: first, middle and last step over the real title screen.
        context.runOnClient(client -> VantaClientPreferences.get().tourSeen = false);
        try {
            captureTitleScreen(context, screen, "1280x720-gui1-tour", 0, 2, 5);
        } finally {
            context.runOnClient(client -> VantaClientPreferences.get().tourSeen = true);
        }

        context.setScreen(() -> null);
        context.waitTicks(1);
        verifyGroundFireInLobby(context);
        captureHudInWorld(context);
    }

    /** The HUD as a player sees it: in a world, with no screen open. */
    private static void captureHudInWorld(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            java.util.List<String> ids = java.util.List.of("KeystrokesHudElement", "FpsHudElement",
                    "mod.vanta-hud.frame_graph", "mod.vanta-hud.coordinates", "mod.vanta-hud.biome",
                    "mod.vanta-hud.inventory", "ArmorHudElement", "PotionEffectsHudElement");
            context.runOnClient(client -> {
                var player = client.player;
                var server = client.getSingleplayerServer();
                server.execute(() -> {
                    var target = server.getPlayerList().getPlayer(player.getUUID());
                    target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.SPEED, 1200, 1));
                    target.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,
                            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_HELMET));
                    target.getInventory().setItem(9,
                            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TOTEM_OF_UNDYING));
                });
                HudManager.init();
                float[][] spots = {{0.02f, 0.55f}, {0.02f, 0.05f}, {0.02f, 0.30f}, {0.02f, 0.12f},
                        {0.02f, 0.18f}, {0.70f, 0.05f}, {0.93f, 0.45f}, {0.80f, 0.30f}};
                for (int i = 0; i < ids.size(); i++) {
                    String id = ids.get(i);
                    HudElement element = HudManager.getElements().stream()
                            .filter(candidate -> candidate.getBackgroundId().equals(id)).findFirst()
                            .orElseThrow(() -> new AssertionError("Missing HUD " + id));
                    element.setPlaced(true);
                    element.restoreLayout(spots[i][0], spots[i][1], id.startsWith("mod.") ? 1.5f : 2.0f);
                    if (id.startsWith("mod.") || id.startsWith("Fps")) {
                        VantaClientPreferences.get().setHudBackgroundEnabled(id, true);
                    }
                }
                HudManager.refreshVisibleElements();
                client.setScreen(null);
            });
            context.waitTicks(40);
            context.takeScreenshot("vanta-hud-ingame");
        }
    }

    /**
     * The title lobby is a real ClientLevel compiled by the same chunk renderer as a joined world and it
     * contains two fire braziers, so it proves the fire hook runs without needing a slow world load in CI.
     */
    private static void dumpClass(String name) {
        try {
            Class<?> type = Class.forName(name);
            System.out.println("[ground-fire-api] CLASS " + type + " super=" + type.getSuperclass()
                    + " interfaces=" + java.util.Arrays.toString(type.getInterfaces()));
            for (var constructor : type.getDeclaredConstructors()) {
                System.out.println("[ground-fire-api] CTOR " + constructor);
            }
            for (var method : type.getDeclaredMethods()) {
                if (!method.isSynthetic()) System.out.println("[ground-fire-api] " + method);
            }
            for (Class<?> nested : type.getDeclaredClasses()) {
                System.out.println("[ground-fire-api] NESTED " + nested);
                for (var method : nested.getDeclaredMethods()) {
                    if (!method.isSynthetic()) System.out.println("[ground-fire-api]   " + method);
                }
            }
        } catch (Throwable error) {
            System.out.println("[ground-fire-api] " + name + " unavailable: " + error);
        }
    }

    private static void verifyGroundFireInLobby(ClientGameTestContext context) {
        context.waitTicks(20);
        int scaled = GroundFireHeightFeature.SCALED_BLOCKS.get() + name.vantaclient.client.feature.GroundFireModel.EMITS.get();
        System.out.println("[ground-fire] scaled fire blocks during lobby chunk compile: " + scaled
                + " tesselateCalls=" + GroundFireHeightFeature.TESSELATE_CALLS.get() + " fireSeen=" + GroundFireHeightFeature.FIRE_SEEN.get() + " active=" + GroundFireHeightFeature.isActive()
                + " scale=" + GroundFireHeightFeature.getHeightScale());
        context.runOnClient(client -> GroundFireHeightFeature.INSTANCE.setEnabled(false));
        if (scaled <= 0) {
            throw new AssertionError("Ground fire hook was never applied to a fire block (scaled=" + scaled + ")");
        }
    }

    private static void verifyGroundFireHeightTransform(ClientGameTestContext context) {
        context.runOnClient(client -> {
            com.mojang.blaze3d.vertex.PoseStack stack =
                    new com.mojang.blaze3d.vertex.PoseStack();
            stack.translate(3.0f, 5.0f, 7.0f);

            var original = stack.last();
            var scaled = GroundFireHeightFeature.scaleQuadPose(original, 0.5f);
            Vector3f base = scaled.pose().transformPosition(0.0f, 0.0f, 0.0f, new Vector3f());
            Vector3f top = scaled.pose().transformPosition(0.0f, 1.0f, 0.0f, new Vector3f());
            Vector3f originalTop = original.pose().transformPosition(0.0f, 1.0f, 0.0f, new Vector3f());

            if (Math.abs(base.x() - 3.0f) > 0.0001f
                    || Math.abs(base.y() - 5.0f) > 0.0001f
                    || Math.abs(base.z() - 7.0f) > 0.0001f
                    || Math.abs(top.y() - 5.5f) > 0.0001f
                    || Math.abs(originalTop.y() - 6.0f) > 0.0001f) {
                throw new AssertionError("Ground fire scaling must shorten each quad from its block-local base "
                        + "without mutating the shared pose. base=" + base + ", top=" + top
                        + ", originalTop=" + originalTop);
            }
        });
    }

    private static void verifyLobbyCamera(ClientGameTestContext context) {
        context.runOnClient(client -> {
            VantaLobbyCamera camera = new VantaLobbyCamera();
            camera.reset();
            float previousYaw = 0.0f;
            for (int frame = 0; frame < 40; frame++) {
                camera.update(99, 99, 100, 100, 0.05f);
                float currentYaw = camera.subjectYaw();
                if (currentYaw + 0.0001f < previousYaw || currentYaw > 18.0001f) {
                    throw new AssertionError("Critically damped gaze must approach its target without overshoot.");
                }
                previousYaw = currentYaw;
            }
            if (Math.abs(camera.sceneYaw() + 1.568f) > 0.002f
                    || Math.abs(camera.scenePitch() - 0.441f) > 0.002f
                    || Math.abs(camera.subjectYaw() - 17.64f) > 0.002f
                    || Math.abs(camera.subjectPitch() - 7.84f) > 0.002f) {
                throw new AssertionError("Lobby gaze spring must converge to its bounded cursor target: scene="
                        + camera.sceneYaw() + "," + camera.scenePitch() + " subject="
                        + camera.subjectYaw() + "," + camera.subjectPitch());
            }

            previousYaw = camera.subjectYaw();
            for (int frame = 0; frame < 60; frame++) {
                camera.update(-1, -1, 100, 100, 0.05f);
                float currentYaw = camera.subjectYaw();
                if (currentYaw - 0.0001f > previousYaw || currentYaw < -0.0001f) {
                    throw new AssertionError("Lobby gaze spring must return monotonically to neutral.");
                }
                previousYaw = currentYaw;
            }
            if (Math.abs(camera.sceneYaw()) > 0.02f
                    || Math.abs(camera.scenePitch()) > 0.02f
                    || Math.abs(camera.subjectYaw()) > 0.1f
                    || Math.abs(camera.subjectPitch()) > 0.1f) {
                throw new AssertionError("Lobby camera must return smoothly to center when the pointer leaves the viewport.");
            }

            VantaLobbyScene.begin();
            VantaLobbyCamera sceneCamera = VantaLobbyScene.camera();
            sceneCamera.update(-1, -1, 100, 100, 0.05f, 5.0, true);
            long uiElapsedBeforeRestart = VantaLobbyScene.elapsedMillis();
            VantaLobbyScene.restartCameraIntro();
            if (sceneCamera.cameraOffsetX() != 0.0f
                    || sceneCamera.cameraOffsetY() != 0.0f
                    || sceneCamera.cameraOffsetZ() != 0.0f
                    || VantaLobbyScene.cameraElapsedMillis() > 1_000L
                    || VantaLobbyScene.elapsedMillis() < uiElapsedBeforeRestart) {
                throw new AssertionError("Restarting the lobby camera after world creation must reset only its clock and pose.");
            }

            VantaLobbyCamera cinematic = new VantaLobbyCamera();
            cinematic.reset();
            cinematic.update(-1, -1, 100, 100, 0.05f, 0.0, true);
            if (Math.abs(cinematic.cameraOffsetX() + 1.85f) > 0.001f
                    || Math.abs(cinematic.cameraOffsetY() - 1.10f) > 0.001f
                    || Math.abs(cinematic.cameraOffsetZ() - 4.20f) > 0.001f) {
                throw new AssertionError("Lobby entrance must begin from its authored 3D crane-in pose.");
            }
            if (Math.abs(cinematic.sceneYaw() + 8.5f) > 0.001f
                    || Math.abs(cinematic.scenePitch() + 2.6f) > 0.001f) {
                throw new AssertionError("Lobby entrance must begin with the authored camera orientation.");
            }

            cinematic.update(-1, -1, 100, 100, 0.05f, 5.0, true);
            if (Math.abs(cinematic.cameraOffsetX()) > 0.08f
                    || Math.abs(cinematic.cameraOffsetY()) > 0.08f
                    || Math.abs(cinematic.cameraOffsetZ()) > 0.08f
                    || Math.abs(cinematic.sceneYaw()) > 0.2f
                    || Math.abs(cinematic.scenePitch()) > 0.2f) {
                throw new AssertionError("Lobby entrance must settle into the resting camera composition.");
            }

            cinematic.update(99, 99, 100, 100, 0.05f, 0.0, false);
            if (cinematic.cameraOffsetX() != 0.0f || cinematic.cameraOffsetY() != 0.0f
                    || cinematic.cameraOffsetZ() != 0.0f
                    || cinematic.sceneYaw() != 0.0f || cinematic.scenePitch() != 0.0f
                    || cinematic.subjectYaw() != 0.0f || cinematic.subjectPitch() != 0.0f
                    || cinematic.avatarHeadYaw() != 0.0f || cinematic.avatarBodyYaw() != 0.0f
                    || cinematic.avatarBreathOffset() != 0.0f) {
                throw new AssertionError("Disabling animations must skip the lobby entrance and idle motion.");
            }
        });
    }

    private static void verifyFocusController(ClientGameTestContext context) {
        context.runOnClient(client -> {
            VantaUiNode first = VantaUiNode.button("First", () -> {});
            VantaUiNode second = VantaUiNode.button("Second", () -> {});
            VantaUiNode disabled = VantaUiNode.button("Disabled", () -> {}).enabled(false);
            VantaUiNode hidden = VantaUiNode.button("Hidden", () -> {}).visible(false);
            VantaUiNode root = VantaUiNode.column(4, 4)
                    .add(first).add(second).add(disabled).add(hidden);
            VantaFocusController focus = new VantaFocusController(root);

            if (focus.cycle(1) != first || focus.focused() != first) {
                throw new AssertionError("Forward focus traversal must start at the first visible enabled control.");
            }
            if (focus.cycle(1) != second || focus.focused() != second) {
                throw new AssertionError("Forward focus traversal must skip disabled and hidden controls.");
            }
            if (focus.cycle(1) != first) {
                throw new AssertionError("Forward focus traversal must wrap.");
            }
            if (focus.cycle(-1) != second) {
                throw new AssertionError("Reverse focus traversal must wrap in the opposite direction.");
            }
            focus.setFocused(disabled);
            if (focus.focused() != null) {
                throw new AssertionError("Disabled nodes must not be accepted as focus targets.");
            }
            focus.setFocused(hidden);
            if (focus.focused() != null) {
                throw new AssertionError("Hidden nodes must not be accepted as focus targets.");
            }
            focus.setFocused(second);
            second.enabled(false);
            focus.setFocused(second);
            if (focus.focused() != null) {
                throw new AssertionError("A focus target becoming disabled must be rejected even when it is already focused.");
            }
            second.enabled(true);
            focus.setFocused(second);
            second.visible(false);
            if (!focus.clearIfDetached() || focus.focused() != null) {
                throw new AssertionError("Focus must be cleared when a target becomes hidden or detached.");
            }
            if (focus.clearIfDetached()) {
                throw new AssertionError("Detached focus cleanup should be idempotent.");
            }
            focus.clear();
        });
    }

    private static void verifyPointerCapture(ClientGameTestContext context) {
        context.runOnClient(client -> {
            double[] value = {0.0};
            VantaUiNode slider = VantaUiNode.slider("Test value", 0.0, 100.0, 10.0,
                    () -> value[0], next -> value[0] = next);
            VantaUiRuntime runtime = new VantaUiRuntime(
                    VantaUiNode.column(0, 0).add(slider));
            runtime.setScale(1.2f);
            runtime.layout(client.font, 320, 200);

            VantaPointerCapture capture = new VantaPointerCapture();
            if (!capture.captureSlider(slider) || capture.type() != VantaPointerCapture.Type.SLIDER) {
                throw new AssertionError("Slider pointer capture must accept a visible slider node.");
            }
            double offsetX = 320 * 0.5 * (1.0 - 1.2f);
            double offsetY = 200 * 0.5 * (1.0 - 1.2f);
            double scaledRight = offsetX + (slider.x() + slider.width()) * 1.2f;
            double scaledCenterY = offsetY + (slider.y() + slider.height() * 0.5) * 1.2f;
            if (!capture.drag(scaledRight, scaledCenterY, offsetX, offsetY, 1.2f)
                    || Math.abs(value[0] - 100.0) > 0.0001) {
                throw new AssertionError("Captured slider drag must correctly map scaled pointer coordinates to its maximum.");
            }
            if (capture.release(1) || !capture.isCaptured()) {
                throw new AssertionError("Non-primary release must not terminate primary pointer capture.");
            }
            if (!capture.release(0) || capture.isCaptured()
                    || capture.type() != VantaPointerCapture.Type.NONE) {
                throw new AssertionError("Primary release must terminate pointer capture.");
            }
            if (capture.captureSlider(VantaUiNode.button("Not a slider", () -> {}))) {
                throw new AssertionError("Pointer capture must reject non-slider nodes.");
            }
            VantaUiNode disabledSlider = VantaUiNode.slider("Disabled", 0.0, 1.0, 0.1,
                    () -> 0.0, next -> {}).enabled(false);
            if (capture.captureSlider(disabledSlider)) {
                throw new AssertionError("Pointer capture must reject disabled slider controls.");
            }
            if (capture.isCaptured()) {
                throw new AssertionError("Rejected capture must leave no active target.");
            }
            runtime.dispose();
        });
    }

    private static void verifyRelayEndpointValidation(ClientGameTestContext context) {
        context.runOnClient(client -> {
            String secure = VantaRelayClient.normalizeBaseUrl("https://relay.example.net");
            if (!"https://relay.example.net/".equals(secure)) {
                throw new AssertionError("HTTPS relay origin was not normalized: " + secure);
            }
            String local = VantaRelayClient.normalizeBaseUrl("http://localhost:8080");
            if (!"http://localhost:8080/".equals(local)) {
                throw new AssertionError("Loopback HTTP development origin was not normalized: " + local);
            }
            assertInvalidRelayEndpoint("http://relay.example.net");
            assertInvalidRelayEndpoint("wss://relay.example.net");
            assertInvalidRelayEndpoint("https://relay.example.net/path");
            assertInvalidRelayEndpoint("https://user:password@relay.example.net");
            assertInvalidRelayEndpoint("https://relay.example.net/?token=secret");

            if (VantaRemoteSessionManager.shouldCancelPendingGuestJoin()
                    || VantaRemoteSessionManager.isHosting()) {
                throw new AssertionError("Remote session manager must start without active sessions.");
            }
        });
    }

    private static void assertInvalidRelayEndpoint(String value) {
        try {
            VantaRelayClient.normalizeBaseUrl(value);
            throw new AssertionError("Relay endpoint must be rejected: " + value);
        } catch (IllegalArgumentException expected) {
            // Invalid endpoints are rejected before network activity begins.
        }
    }

    private static void verifyWorldShareStateWithoutWorld(ClientGameTestContext context) {
        context.runOnClient(client -> {
            VantaLanHostingService.Status status = VantaLanHostingService.status();
            if (status.state() != VantaLanHostingService.State.NO_WORLD || status.port() != -1) {
                throw new AssertionError("World sharing must report NO_WORLD when no integrated server exists: "
                        + status);
            }
            VantaLanHostingService.Status start = VantaLanHostingService.start(
                    net.minecraft.world.level.GameType.SURVIVAL, false);
            if (start.state() != VantaLanHostingService.State.NO_WORLD || start.port() != -1) {
                throw new AssertionError("World sharing must not try to publish a missing world: " + start);
            }
        });
    }

    private static void verifyLoopbackTcpBridge(ClientGameTestContext context) {
        context.runOnClient(client -> {
            InetAddress loopback = InetAddress.getLoopbackAddress();
            try (ServerSocket echoServer = new ServerSocket(0, 2, loopback)) {
                Thread echoWorker = new Thread(() -> {
                    try (Socket socket = echoServer.accept()) {
                        byte[] buffer = new byte[1024];
                        int read;
                        while ((read = socket.getInputStream().read(buffer)) != -1) {
                            socket.getOutputStream().write(buffer, 0, read);
                            socket.getOutputStream().flush();
                        }
                        socket.shutdownOutput();
                    } catch (IOException exception) {
                        if (!echoServer.isClosed()) {
                            throw new AssertionError("Loopback echo server failed.", exception);
                        }
                    }
                }, "Vanta bridge echo test");
                echoWorker.setDaemon(true);
                echoWorker.start();

                try (LoopbackTcpBridge bridge = LoopbackTcpBridge.listen(() -> {
                    Socket upstream = new Socket();
                    upstream.connect(new InetSocketAddress(loopback, echoServer.getLocalPort()), 2_000);
                    upstream.setSoTimeout(2_000);
                    return LoopbackTcpBridge.fromSocket(upstream);
                }, 2)) {
                    if (!bridge.address().getAddress().isLoopbackAddress()) {
                        throw new AssertionError("A Vanta tunnel listener must bind to loopback only: "
                                + bridge.address());
                    }

                    byte[] payload = new byte[] {
                            0x00, 0x01, 0x7F, (byte) 0x80, (byte) 0xFF, 0x21, 0x42, 0x00
                    };
                    try (Socket clientSocket = new Socket()) {
                        clientSocket.connect(bridge.address(), 2_000);
                        clientSocket.setSoTimeout(2_000);
                        clientSocket.getOutputStream().write(payload);
                        clientSocket.getOutputStream().flush();
                        clientSocket.shutdownOutput();

                        byte[] echoed = clientSocket.getInputStream().readNBytes(payload.length);
                        if (!Arrays.equals(payload, echoed)) {
                            throw new AssertionError("Loopback tunnel corrupted binary payload: "
                                    + Arrays.toString(echoed));
                        }
                        if (clientSocket.getInputStream().read() != -1) {
                            throw new AssertionError("Loopback tunnel did not propagate the remote half-close.");
                        }
                    }
                }
            } catch (IOException exception) {
                throw new AssertionError("Loopback TCP bridge failed its local forwarding test.", exception);
            }
        });
    }

    private static double[] screenPoint(VantaUiRuntime runtime,
                                         double layoutX, double layoutY) {
        return runtime.toScreenCoordinates(layoutX, layoutY);
    }

    private static void verifyResponsiveUiViewport(ClientGameTestContext context) {
        int[][] titleViewports = {{640, 360}, {480, 270}, {320, 180}, {1280, 720}};
        for (int[] viewport : titleViewports) {
            int screenWidth = viewport[0];
            int screenHeight = viewport[1];
            int buttonWidth = VantaMenuStyle.menuButtonWidth(screenWidth);
            int buttonHeight = VantaMenuStyle.menuButtonHeight(screenHeight);
            int gap = VantaMenuStyle.menuButtonGap(screenHeight);
            int top = VantaMenuStyle.menuTop(screenHeight);
            int[] settings = VantaMenuStyle.titleBrandBounds(screenWidth, screenHeight);
            int utilityTop = screenHeight - ((screenHeight < 520 || screenWidth < 420) ? 48 : 88);
            if (buttonWidth > screenWidth || VantaMenuStyle.menuLeft(screenWidth) < 0
                    || top < 0 || top + 3 * (buttonHeight + gap)
                    > settings[1] || settings[0] < 0 || settings[0] + settings[2] > screenWidth
                    || settings[1] + settings[3] > utilityTop - 4) {
                throw new AssertionError("Title menu controls overlap or escape the GUI viewport at "
                        + screenWidth + "x" + screenHeight + ".");
            }
        }
        if (name.vantaclient.client.gui.menu.ModsPage.columnsFor(900) != 4
                || name.vantaclient.client.gui.menu.ModsPage.columnsFor(759) != 3
                || name.vantaclient.client.gui.menu.ModsPage.columnsFor(520) != 3
                || name.vantaclient.client.gui.menu.ModsPage.columnsFor(519) != 2) {
            throw new AssertionError("Mod grid breakpoints must select two, three or four columns deterministically.");
        }
        context.runOnClient(client -> {
            int[][] viewports = {{1280, 720}, {960, 540}, {640, 360}, {480, 270}};
            float[] scales = {0.8f, 1.0f, 1.2f};
            for (int[] viewport : viewports) {
                int screenWidth = viewport[0];
                int screenHeight = viewport[1];
                for (float preferredScale : scales) {
                    VantaUiNode root = VantaUiNode.column(0, 0);
                    VantaUiRuntime runtime = new VantaUiRuntime(root);
                    runtime.setScale(preferredScale);
                    runtime.layout(client.font, screenWidth, screenHeight);

                    float guiScale = (float) client.getWindow().getGuiScale();
                    float effectiveScale = preferredScale / Math.max(1.0f, guiScale);
                    float offsetX = screenWidth * 0.5f * (1.0f - effectiveScale);
                    float offsetY = screenHeight * 0.5f * (1.0f - effectiveScale);
                    float left = offsetX + root.x() * effectiveScale;
                    float top = offsetY + root.y() * effectiveScale;
                    float right = offsetX + (root.x() + root.width()) * effectiveScale;
                    float bottom = offsetY + (root.y() + root.height()) * effectiveScale;
                    float expectedMarginX = screenWidth * 0.025f;
                    float expectedMarginY = screenHeight * 0.035f;
                    if (Math.abs(left - expectedMarginX) > 2.5f
                            || Math.abs(top - expectedMarginY) > 2.5f
                            || Math.abs((screenWidth - right) - expectedMarginX) > 2.5f
                            || Math.abs((screenHeight - bottom) - expectedMarginY) > 2.5f) {
                        throw new AssertionError("Percentage-anchored UI escaped its viewport at "
                                + screenWidth + "x" + screenHeight + " / preferred scale "
                                + preferredScale + ": " + left + "," + top + " to " + right + "," + bottom
                                + " expected margins " + expectedMarginX + "x" + expectedMarginY + ".");
                    }
                    if (Math.abs(VantaUiRuntime.designWidth(screenWidth, screenHeight)
                            - screenWidth) > 0.1f
                            || Math.abs(VantaUiRuntime.designHeight(screenWidth, screenHeight)
                            - screenHeight) > 0.1f) {
                        throw new AssertionError("Responsive breakpoints must use Minecraft GUI coordinates, not framebuffer-scaled dimensions.");
                    }
                    runtime.dispose();

                    VantaUiNode boundedRoot = VantaUiNode.column(0, 0);
                    VantaUiRuntime boundedRuntime = new VantaUiRuntime(boundedRoot);
                    boundedRuntime.setScale(preferredScale);
                    boundedRuntime.setMaxViewportSize(1200, 760);
                    boundedRuntime.layout(client.font, screenWidth, screenHeight);
                    float boundedOffsetX = screenWidth * 0.5f * (1.0f - effectiveScale);
                    float boundedOffsetY = screenHeight * 0.5f * (1.0f - effectiveScale);
                    float boundedLeft = boundedOffsetX + boundedRoot.x() * effectiveScale;
                    float boundedTop = boundedOffsetY + boundedRoot.y() * effectiveScale;
                    float boundedRight = boundedOffsetX
                            + (boundedRoot.x() + boundedRoot.width()) * effectiveScale;
                    float boundedBottom = boundedOffsetY
                            + (boundedRoot.y() + boundedRoot.height()) * effectiveScale;
                    if (boundedRoot.width() > 1200 || boundedRoot.height() > 760
                            || Math.abs((boundedLeft + boundedRight) * 0.5f - screenWidth * 0.5f) > 2.5f
                            || Math.abs((boundedTop + boundedBottom) * 0.5f - screenHeight * 0.5f) > 2.5f) {
                        throw new AssertionError("Bounded UI viewport must remain centered and respect its coordinate-space maximum at "
                                + screenWidth + "x" + screenHeight + ".");
                    }
                    boundedRuntime.dispose();
                }
            }
        });
    }

    private static void verifyProgressComponent(ClientGameTestContext context) {
        context.runOnClient(client -> {
            VantaUiNode progress = VantaUiNode.progressIndicator("Checking local files");
            if (progress.kind() != VantaUiNode.Kind.PROGRESS || progress.isInteractive()) {
                throw new AssertionError("Progress indicators must be presentation nodes, not controls.");
            }

            VantaUiRuntime runtime = new VantaUiRuntime(
                    VantaUiNode.column(4, 8).width(320).height(90).add(progress));
            runtime.layout(client.font, 360, 160);
            if (progress.width() <= 0 || progress.height() != 30) {
                throw new AssertionError("Progress indicator layout produced invalid bounds: "
                        + progress.width() + "x" + progress.height());
            }
            runtime.dispose();

            float atSixtyFps = 0.0f;
            for (int frame = 0; frame < 60; frame++) {
                atSixtyFps = VantaUiMotion.advancePingPongPhase(
                        atSixtyFps, 1.0f / 60.0f, 0.9f, true);
            }
            float atThirtyFps = 0.0f;
            for (int frame = 0; frame < 30; frame++) {
                atThirtyFps = VantaUiMotion.advancePingPongPhase(
                        atThirtyFps, 1.0f / 30.0f, 0.9f, true);
            }
            if (Math.abs(atSixtyFps - atThirtyFps) > 0.0002f) {
                throw new AssertionError("Progress motion must be frame-rate independent: 60 FPS="
                        + atSixtyFps + ", 30 FPS=" + atThirtyFps);
            }
            if (VantaUiMotion.advancePingPongPhase(0.25f, 1.0f / 60.0f, 0.9f, false) != 0.5f) {
                throw new AssertionError("Progress motion must remain static when animations are disabled.");
            }
            if (VantaUiMotion.advancePingPongPhase(Float.NaN, 1.0f / 60.0f, 0.9f, true) != 0.0f) {
                throw new AssertionError("Progress motion must recover from a non-finite phase.");
            }
        });
    }

    private static void verifyGlassSurfaceSystem() {
        VantaTheme theme = VantaCompose.theme();
        if (theme.blurStrategy() != VantaTheme.BackdropBlurStrategy.MINECRAFT_GUI_RENDER_GRAPH) {
            throw new AssertionError("VantaCompose must use Minecraft's GUI render-graph blur.");
        }
        if (!VantaCompose.Screen.class.isAssignableFrom(VantaSettingsScreen.class)
                || !VantaCompose.Screen.class.isAssignableFrom(VantaIntegrationsScreen.class)
                || !VantaCompose.Screen.class.isAssignableFrom(VantaModrinthBrowserScreen.class)
                || !VantaCompose.Screen.class.isAssignableFrom(VantaIntegrationSettingsScreen.class)
                || !VantaCompose.Screen.class.isAssignableFrom(VantaWorldShareScreen.class)
                || !VantaCompose.Screen.class.isAssignableFrom(HudEditorScreen.class)) {
            throw new AssertionError("Every primary Vanta surface must opt into the glass backdrop.");
        }
        int minimumAlpha = VantaCompose.resolveTintAlpha(VantaCompose.Material.PANEL, 0.72f);
        int maximumAlpha = VantaCompose.resolveTintAlpha(VantaCompose.Material.PANEL, 0.98f);
        if (minimumAlpha <= 0 || maximumAlpha <= minimumAlpha || maximumAlpha > 255) {
            throw new AssertionError("Glass opacity must remain bounded and preference-controlled.");
        }
        if (VantaCompose.resolveTintAlpha(VantaCompose.Material.POPOVER, 0.85f)
                <= VantaCompose.resolveTintAlpha(VantaCompose.Material.CARD, 0.85f)) {
            throw new AssertionError("Popover glass must be denser than card glass for legibility.");
        }
        if (theme.spacing().xs() != 4 || theme.spacing().xxl() != 24
                || theme.spacing().controlHeight() <= 0
                || theme.motion().hoverRate() <= 0.0f
                || theme.glass().popoverAlpha() <= theme.glass().cardAlpha()
                || theme.typography().displaySize() < theme.typography().headingSize()
                || theme.palette().success() == theme.palette().danger()) {
            throw new AssertionError("VantaCompose token groups must expose coherent layout, typography, palette, motion and glass values.");
        }
        try {
            new VantaTheme(null, theme.spacing(), theme.typography(), theme.glass(),
                    theme.motion(), theme.blurStrategy());
            throw new AssertionError("A theme with a missing token group must be rejected.");
        } catch (IllegalArgumentException expected) {
            // Invalid theme snapshots must fail at construction, not during rendering.
        }
    }

    private static void verifyComposeStateAndConstraints() {
        VantaState<Integer> state = new VantaState<>(2);
        int[] notifications = {0};
        try (AutoCloseable subscription = state.subscribe(value -> notifications[0] += value, true)) {
            if (state.revision() != 0 || notifications[0] != 2) {
                throw new AssertionError("State subscriptions must optionally emit the initial value without changing revision.");
            }
            if (!state.update(value -> value + 3) || state.get() != 5 || state.revision() != 1
                    || notifications[0] != 7) {
                throw new AssertionError("State update must atomically change value, revision and notify listeners.");
            }
            if (state.set(5) || state.revision() != 1) {
                throw new AssertionError("Equal state writes must not emit or advance revision.");
            }
        } catch (Exception exception) {
            throw new AssertionError("State subscription lifecycle failed.", exception);
        }
        if (state.subscriberCount() != 0 || !state.set(8) || state.revision() != 2) {
            throw new AssertionError("Closed subscriptions must detach and unchanged values remain no-ops.");
        }

        VantaLayoutConstraints constraints = new VantaLayoutConstraints(40, 20, 200, 100);
        if (constraints.constrainWidth(10) != 40 || constraints.constrainHeight(500) != 100
                || constraints.constrainWidth(150, 80) != 80
                || constraints.constrainHeight(10, 12) != 12) {
            throw new AssertionError("Layout constraints must honor min/max bounds and available space.");
        }
        VantaLayoutConstraints resized = constraints.withMinimum(60, 30).withMaximum(120, 80);
        if (resized.constrainWidth(20) != 60 || resized.constrainHeight(90) != 80
                || constraints.minWidth() != 40) {
            throw new AssertionError("Constraint updates must be immutable and preserve independent snapshots.");
        }
    }

    private static void verifyInteractionCoordinator() {
        VantaUiNode root = VantaUiNode.column(4, 2);
        VantaUiNode first = VantaUiNode.button("First", () -> {});
        VantaUiNode slider = VantaUiNode.slider("Test slider", 0.0, 1.0, 0.1,
                () -> 0.5, value -> {});
        VantaUiNode second = VantaUiNode.button("Second", () -> {});
        root.add(first).add(slider).add(second);

        VantaInteractionController interactions = new VantaInteractionController(root);
        if (interactions.cycleFocus(1) != first || interactions.cycleFocus(1) != slider
                || interactions.cycleFocus(1) != second || interactions.cycleFocus(1) != first) {
            throw new AssertionError("Unified interaction coordinator must preserve wrapped focus traversal.");
        }
        if (!interactions.captureSlider(slider)
                || interactions.pointerCaptureType() != VantaPointerCapture.Type.SLIDER
                || interactions.pointerCaptureTarget() != slider
                || !interactions.hasPointerCapture()) {
            throw new AssertionError("Interaction coordinator failed to acquire slider pointer capture.");
        }
        if (interactions.releasePointer(1) || !interactions.hasPointerCapture()) {
            throw new AssertionError("Non-primary pointer release must not cancel primary capture.");
        }
        if (!interactions.releasePointer(0) || interactions.hasPointerCapture()) {
            throw new AssertionError("Primary release must terminate pointer capture.");
        }
        if (!interactions.captureSlider(slider)) {
            throw new AssertionError("Slider capture should be reacquirable after release.");
        }
        slider.enabled(false);
        interactions.validateFocus();
        if (interactions.hasPointerCapture()) {
            throw new AssertionError("Disabled controls must lose stale pointer capture during validation.");
        }
        slider.enabled(true);
        interactions.focus(second);
        interactions.clear();
        if (interactions.focused() != null || interactions.hasPointerCapture()) {
            throw new AssertionError("Interaction disposal must clear focus and pointer capture together.");
        }
    }

    private static void verifyUiMotion(ClientGameTestContext context) {
        context.runOnClient(client -> {
            float atSixtyFps = 0.0f;
            for (int frame = 0; frame < 60; frame++) {
                atSixtyFps = VantaUiMotion.approach(
                        atSixtyFps, 1.0f, 12.0f, 1.0f / 60.0f, true);
            }

            float atThirtyFps = 0.0f;
            for (int frame = 0; frame < 30; frame++) {
                atThirtyFps = VantaUiMotion.approach(
                        atThirtyFps, 1.0f, 12.0f, 1.0f / 30.0f, true);
            }

            if (Math.abs(atSixtyFps - atThirtyFps) > 0.0002f) {
                throw new AssertionError("UI easing must be frame-rate independent: 60 FPS="
                        + atSixtyFps + ", 30 FPS=" + atThirtyFps);
            }
            if (VantaUiMotion.frameDeltaSeconds(0L, 500_000_000L)
                    != VantaUiMotion.DEFAULT_FRAME_DELTA_SECONDS) {
                throw new AssertionError("The first UI frame must use the nominal 60 FPS delta.");
            }
            if (VantaUiMotion.frameDeltaSeconds(1L, 100_000_001L)
                    != VantaUiMotion.MAX_FRAME_DELTA_SECONDS) {
                throw new AssertionError("Long UI frames must be capped to prevent animation jumps.");
            }
            if (VantaUiMotion.frameDeltaSeconds(100L, 90L) != 0.0f) {
                throw new AssertionError("A non-monotonic frame timestamp must not produce negative delta.");
            }
            if (VantaUiMotion.approach(0.25f, 1.0f, 12.0f, 1.0f / 60.0f, false) != 1.0f) {
                throw new AssertionError("Disabling interface animations must snap controls to their target.");
            }
            if (VantaUiMotion.approach(Float.NaN, 1.0f, 12.0f, 1.0f / 60.0f, true) != 1.0f) {
                throw new AssertionError("UI motion must recover cleanly from a non-finite current value.");
            }
        });
    }

    private static void verifyScrollbarThumbDragging(ClientGameTestContext context) {
        context.runOnClient(client -> {
            VantaUiNode scroll = VantaUiNode.column(2, 4)
                    .width(220).height(120).scrollable();
            VantaUiNode firstRow = VantaUiNode.text("First scroll row");
            scroll.add(firstRow);
            for (int index = 1; index < 36; index++) {
                scroll.add(VantaUiNode.text("Scrollable row " + index));
            }

            VantaUiRuntime runtime = new VantaUiRuntime(scroll);
            runtime.layout(client.font, 320, 220);
            int initialY = firstRow.y();
            int viewportHeight = scroll.height() - 8;
            int contentHeight = 36 * 14 + 35 * 2;
            int thumbHeight = Math.min(viewportHeight,
                    Math.max(12, viewportHeight * viewportHeight / contentHeight));
            int trackX = scroll.x() + scroll.width() - 2;
            int trackTop = scroll.y() + 4;
            double thumbCenter = trackTop + thumbHeight / 2.0;
            double bottomThumbCenter = trackTop + viewportHeight - thumbHeight / 2.0;

            double[] thumbStart = screenPoint(runtime, trackX, thumbCenter);
            double[] thumbEnd = screenPoint(runtime, trackX, bottomThumbCenter);
            if (!runtime.mouseClicked(thumbStart[0], thumbStart[1], 0, client.font)) {
                throw new AssertionError("Scrollable UI did not capture the scrollbar thumb.");
            }
            if (!runtime.mouseDragged(thumbEnd[0], thumbEnd[1], 0)) {
                throw new AssertionError("Scrollbar thumb did not retain pointer capture.");
            }
            runtime.mouseReleased(0);
            runtime.layout(client.font, 320, 220);
            if (firstRow.y() >= initialY) {
                throw new AssertionError("Dragging the scrollbar thumb did not scroll the content.");
            }
            runtime.dispose();
        });
    }

    private static void verifyDropdownPopupOverlay(ClientGameTestContext context) {
        context.runOnClient(client -> {
            String[] selected = {"Option 0"};
            List<String> options = java.util.stream.IntStream.range(0, 12)
                    .mapToObj(index -> "Option " + index)
                    .toList();

            VantaUiNode scroll = VantaUiNode.column(2, 6)
                    .width(240).height(110).scrollable();
            for (int index = 0; index < 6; index++) {
                scroll.add(VantaUiNode.text("Setting row " + index).height(22));
            }
            VantaUiNode dropdown = VantaUiNode.dropdown("Display mode", options,
                    () -> selected[0], value -> selected[0] = value).height(32);
            scroll.add(dropdown);

            VantaUiNode root = VantaUiNode.column(0, 0).add(scroll);
            VantaUiRuntime runtime = new VantaUiRuntime(root);
            runtime.layout(client.font, 320, 220);
            int originalHeight = dropdown.height();
            int scrollX = scroll.x() + 12;
            int scrollY = scroll.y() + scroll.height() - 10;
            double[] parentScrollPoint = screenPoint(runtime, scrollX, scrollY);
            if (!runtime.mouseScrolled(parentScrollPoint[0], parentScrollPoint[1], -30.0)) {
                throw new AssertionError("Scrollable parent did not accept the wheel input.");
            }
            // Wheel scrolling is intentionally eased during render. Advance the same
            // production animation deterministically before testing the newly revealed row.
            if (!runtime.advanceScrollAnimations(1.0f)) {
                throw new AssertionError("Scrollable parent did not advance toward its wheel target.");
            }
            runtime.layout(client.font, 320, 220);

            double controlX = dropdown.x() + dropdown.width() - 12;
            double controlY = dropdown.y() + 12;
            double[] controlPoint = screenPoint(runtime, controlX, controlY);
            if (!runtime.mouseClicked(controlPoint[0], controlPoint[1], 0, client.font)) {
                throw new AssertionError("Dropdown control did not open.");
            }
            runtime.layout(client.font, 320, 220);
            VantaUiNode.DropdownPopupBounds popup = runtime.dropdownPopupBounds();
            if (popup == null || popup.visibleOptions() <= 0 || popup.width() <= 0
                    || popup.y() < 0 || popup.y() + popup.height() > Math.round(220 / VantaUiRuntime.viewportFitScale(320, 220))) {
                throw new AssertionError("Dropdown popup was not positioned inside the viewport: " + popup);
            }
            if (dropdown.height() != originalHeight) {
                throw new AssertionError("Opening a dropdown must not expand or reflow its parent layout.");
            }

            int clipTop = scroll.y() + 6;
            int clipBottom = scroll.y() + scroll.height() - 6;
            if (popup.y() >= clipTop && popup.y() + popup.height() <= clipBottom) {
                throw new AssertionError("Dropdown popup did not escape its scrollable parent's scissor.");
            }

            double[] popupScrollPoint = screenPoint(runtime,
                    popup.x() + popup.width() - 10, popup.y() + 10);
            if (!runtime.mouseScrolled(popupScrollPoint[0], popupScrollPoint[1], -2.0)) {
                throw new AssertionError("Dropdown popup did not capture its own mouse-wheel input.");
            }
            VantaUiNode.DropdownPopupBounds scrolledPopup = runtime.dropdownPopupBounds();
            if (scrolledPopup == null || scrolledPopup.firstOption() != 2) {
                throw new AssertionError("Scrolling the dropdown did not advance its visible option window: "
                        + scrolledPopup);
            }

            double[] optionPoint = screenPoint(runtime,
                    scrolledPopup.x() + 12, scrolledPopup.y() + 11);
            if (!runtime.mouseClicked(optionPoint[0], optionPoint[1], 0, client.font)) {
                throw new AssertionError("Scrolled dropdown option did not receive the click.");
            }
            if (!"Option 2".equals(selected[0]) || runtime.dropdownPopupBounds() != null) {
                throw new AssertionError("Scrolled dropdown option selection failed: " + selected[0]);
            }

            runtime.layout(client.font, 320, 220);
            if (!runtime.mouseClicked(controlPoint[0], controlPoint[1], 0, client.font)) {
                throw new AssertionError("Dropdown did not reopen for keyboard interaction.");
            }
            runtime.layout(client.font, 320, 220);
            if (!runtime.keyPressed(264, false) || !runtime.keyPressed(257, false)) {
                throw new AssertionError("Dropdown did not accept keyboard navigation and confirmation.");
            }
            if (!"Option 3".equals(selected[0]) || runtime.dropdownPopupBounds() != null) {
                throw new AssertionError("Keyboard dropdown selection failed: " + selected[0]);
            }

            runtime.layout(client.font, 320, 220);
            double[] finalControlPoint = screenPoint(runtime,
                    dropdown.x() + dropdown.width() - 12, dropdown.y() + 12);
            if (!runtime.mouseClicked(finalControlPoint[0], finalControlPoint[1], 0, client.font)) {
                throw new AssertionError("Dropdown did not reopen for parent-scroll dismissal.");
            }
            runtime.layout(client.font, 320, 220);
            double[] dismissPoint = screenPoint(runtime,
                    scroll.x() + 12, scroll.y() + 12);
            if (!runtime.mouseScrolled(dismissPoint[0], dismissPoint[1], -1.0)
                    || runtime.dropdownPopupBounds() != null) {
                throw new AssertionError("Scrolling the parent viewport did not dismiss its dropdown.");
            }
            runtime.dispose();
        });
    }

    private static void verifyConnectedHudBackgrounds(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var rectangles = java.util.List.of(
                    new HudBackgroundRenderer.Bounds(10, 10, 40, 20),
                    new HudBackgroundRenderer.Bounds(43, 10, 70, 20),
                    new HudBackgroundRenderer.Bounds(73, 10, 90, 20),
                    new HudBackgroundRenderer.Bounds(10, 25, 40, 35)
            );
            var merged = HudBackgroundRenderer.mergeConnectedBounds(rectangles, 4);
            if (merged.size() != 2) {
                throw new AssertionError("HUD backgrounds did not merge the transitive group: " + merged);
            }
            boolean joined = merged.stream().anyMatch(bounds ->
                    bounds.left() == 10 && bounds.top() == 10
                            && bounds.right() == 90 && bounds.bottom() == 20);
            if (!joined) {
                throw new AssertionError("Connected HUD background bounds were not unioned: " + merged);
            }
            var strict = HudBackgroundRenderer.mergeConnectedBounds(rectangles, 2);
            if (strict.size() != 4) {
                throw new AssertionError("The configured connection distance was not respected: " + strict);
            }
            var overlapping = HudBackgroundRenderer.mergeConnectedBounds(java.util.List.of(
                    new HudBackgroundRenderer.Bounds(100, 100, 130, 120),
                    new HudBackgroundRenderer.Bounds(120, 110, 150, 130)
            ), 0);
            if (overlapping.size() != 1
                    || overlapping.get(0).left() != 100
                    || overlapping.get(0).top() != 100
                    || overlapping.get(0).right() != 150
                    || overlapping.get(0).bottom() != 130) {
                throw new AssertionError("Overlapping backgrounds must be unioned even with gap-bridging off: "
                        + overlapping);
            }
            var noPhantomConnection = HudBackgroundRenderer.mergeConnectedBounds(java.util.List.of(
                    new HudBackgroundRenderer.Bounds(0, 0, 10, 10),
                    new HudBackgroundRenderer.Bounds(14, 0, 24, 10),
                    new HudBackgroundRenderer.Bounds(10, 14, 14, 24)
            ), 4);
            if (noPhantomConnection.size() != 2) {
                throw new AssertionError("A union's empty bounding-box area must not connect unrelated HUDs: "
                        + noPhantomConnection);
            }
        });
    }

    private static void verifyKeybindCaptureLifecycle(ClientGameTestContext context) {
        context.runOnClient(client -> {
            KeyMapping mapping = Keybinds.guiKey;
            if (mapping == null) {
                throw new AssertionError("Vanta key mappings were not registered before the Controls test.");
            }
            String originalKey = mapping.saveString();
            String conflictingKey = Keybinds.fullbrightKey.saveString();
            List<FeatureKeybinds.Binding> featureBindings = FeatureKeybinds.bindings();
            if (featureBindings.size() != FeatureRegistry.FEATURES.size()
                    || featureBindings.stream().map(FeatureKeybinds.Binding::feature).distinct().count()
                    != featureBindings.size()) {
                throw new AssertionError("Every registered feature must have exactly one feature shortcut.");
            }
            for (FeatureKeybinds.Binding binding : featureBindings) {
                if (FeatureKeybinds.mappingFor(binding.feature()) != binding.mapping()) {
                    throw new AssertionError("Feature keybinding lookup returned a different mapping.");
                }
                boolean foundInOptions = false;
                for (KeyMapping candidate : client.options.keyMappings) {
                    if (candidate == binding.mapping()) {
                        foundInOptions = true;
                        break;
                    }
                }
                if (!foundInOptions) {
                    throw new AssertionError("Feature shortcut was not registered with Minecraft options: "
                            + binding.feature().getName());
                }
            }
            FeatureKeybinds.Binding featureBinding = featureBindings.getFirst();
            String originalFeatureKey = featureBinding.mapping().saveString();
            VantaSettingsScreen screen = new VantaSettingsScreen(null);
            try {
                featureBinding.mapping().setKey(InputConstants.getKey(conflictingKey));
                KeyMapping.resetMapping();
                if (!screen.hasBindingConflict(featureBinding.mapping())) {
                    throw new AssertionError("Feature shortcuts must participate in Minecraft/Vanta conflict detection.");
                }
                featureBinding.mapping().setKey(InputConstants.getKey(originalFeatureKey));
                KeyMapping.resetMapping();
                mapping.setKey(InputConstants.getKey(conflictingKey));
                KeyMapping.resetMapping();
                if (!screen.hasBindingConflict(mapping)) {
                    throw new AssertionError("The Controls page did not detect a duplicate Minecraft/Vanta binding.");
                }
                mapping.setKey(InputConstants.getKey(originalKey));
                KeyMapping.resetMapping();
                client.setScreen(screen);

                screen.beginKeyCapture(mapping);
                KeyEvent xKey = new KeyEvent(GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_X, 0);
                if (!Keybinds.isCaptureActive() || !screen.keyPressed(xKey)) {
                    throw new AssertionError("Keyboard key capture did not enter its active state.");
                }
                if (!mapping.saveString().equals(InputConstants.getKey(xKey).getName())) {
                    throw new AssertionError("The selected keyboard binding was not applied.");
                }
                if (!Keybinds.isCaptureActive()) {
                    throw new AssertionError("Gameplay hotkeys must remain suppressed until key release.");
                }
                if (!screen.keyReleased(xKey) || Keybinds.isCaptureActive()) {
                    throw new AssertionError("Keyboard capture suppression did not end on key release.");
                }

                screen.beginKeyCapture(mapping);
                KeyEvent escape = new KeyEvent(GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_ESCAPE, 0);
                if (!screen.keyPressed(escape) || !Keybinds.isCaptureActive()) {
                    throw new AssertionError("Escape did not cancel capture while retaining release suppression.");
                }
                if (!mapping.saveString().equals(InputConstants.getKey(xKey).getName())) {
                    throw new AssertionError("Cancelling a capture changed the current binding.");
                }
                if (!screen.keyReleased(escape) || Keybinds.isCaptureActive()) {
                    throw new AssertionError("Escape release did not clear the capture guard.");
                }

                screen.beginKeyCapture(mapping);
                KeyEvent backspace = new KeyEvent(
                        GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_BACKSPACE, 0);
                if (!screen.keyPressed(backspace)) {
                    throw new AssertionError("Backspace was not handled as the unbind command.");
                }
                if (!mapping.isUnbound()) {
                    throw new AssertionError("Backspace did not unbind the selected Vanta shortcut.");
                }
                if (!screen.keyReleased(backspace) || Keybinds.isCaptureActive()) {
                    throw new AssertionError("Unbind capture guard did not clear on key release.");
                }
            } finally {
                mapping.setKey(InputConstants.getKey(originalKey));
                featureBinding.mapping().setKey(InputConstants.getKey(originalFeatureKey));
                KeyMapping.resetMapping();
                client.options.save();
                Keybinds.setCaptureActive(false);
                client.setScreen(null);
            }
        });
    }

    private static void verifyAdaptiveEntityDistancePolicy(ClientGameTestContext context) {
        context.runOnClient(client -> {
            DropperUtilsConfig defaults = new DropperUtilsConfig();
            if (!defaults.performanceOptimizer || !defaults.adaptiveEntityDistance
                    || !defaults.farViewWorkerAdaptive || defaults.farViewAdaptive) {
                throw new AssertionError("New Vanta configurations must enable adaptive performance features by default without coupling worker pacing to adaptive detail distance.");
            }

            double reduced = AdaptiveEntityDistanceController.calculateNextScale(
                    1.0, 1.0, 0.65, 28.0, 42);
            if (Math.abs(reduced - 0.75) > 0.0001) {
                throw new AssertionError("Over-budget rendering did not reduce entity distance gradually: "
                        + reduced);
            }

            double gpuBoundReduced = AdaptiveEntityDistanceController.calculateNextScale(
                    1.0, 1.0, 0.65, 14.0, 42);
            if (Math.abs(gpuBoundReduced - 0.75) > 0.0001) {
                throw new AssertionError("Low-FPS scenes must trigger entity-distance relief even when CPU render submission is below budget: "
                        + gpuBoundReduced);
            }

            double floor = AdaptiveEntityDistanceController.calculateNextScale(
                    0.75, 1.0, 0.65, 30.0, 40);
            if (Math.abs(floor - 0.65) > 0.0001) {
                throw new AssertionError("Adaptive entity distance did not respect its configured floor: "
                        + floor);
            }

            double recovered = AdaptiveEntityDistanceController.calculateNextScale(
                    0.65, 1.0, 0.65, 8.0, 120);
            if (Math.abs(recovered - 0.775) > 0.0001) {
                throw new AssertionError("Entity distance did not recover gradually with frame headroom: "
                        + recovered);
            }

            double customMaximum = AdaptiveEntityDistanceController.calculateNextScale(
                    1.0, 2.0, 0.5, 8.0, 120);
            if (Math.abs(customMaximum - 1.125) > 0.0001) {
                throw new AssertionError("Adaptive recovery did not preserve the user's custom ceiling: "
                        + customMaximum);
            }

            double unchanged = AdaptiveEntityDistanceController.calculateNextScale(
                    0.8, 1.0, 0.65, 17.0, 60);
            if (Math.abs(unchanged - 0.8) > 0.0001) {
                throw new AssertionError("The adaptive policy changed distance without overload or headroom: "
                        + unchanged);
            }

            double noMeasurements = AdaptiveEntityDistanceController.calculateNextScale(
                    0.8, 1.0, 0.65, 0.0, 0);
            if (Math.abs(noMeasurements - 0.8) > 0.0001) {
                throw new AssertionError("The adaptive policy changed distance without fresh measurements: "
                        + noMeasurements);
            }

            double minimumBound = AdaptiveEntityDistanceController.calculateNextScale(
                    0.5, 1.0, 0.5, 30.0, 30);
            if (Math.abs(minimumBound - 0.5) > 0.0001) {
                throw new AssertionError("Adaptive entity distance went below Minecraft's supported minimum: "
                        + minimumBound);
            }
        });
    }

    private static void verifyFarTerrainPlanningMath(ClientGameTestContext context) {
        context.runOnClient(client -> {
            int forestTrees = 0;
            int plainsTrees = 0;
            int oceanTrees = 0;
            int netherTrees = 0;
            int repeatedForestTrees = 0;
            for (int z = -256; z <= 256; z += 8) {
                for (int x = -256; x <= 256; x += 8) {
                    if (FarTerrainVegetation.shouldPlaceTree("forest", x, z)) forestTrees++;
                    if (FarTerrainVegetation.shouldPlaceTree("plains", x, z)) plainsTrees++;
                    if (FarTerrainVegetation.shouldPlaceTree("deep_ocean", x, z)) oceanTrees++;
                    if (FarTerrainVegetation.shouldPlaceTree("nether_wastes", x, z)
                            || FarTerrainVegetation.shouldPlaceTree("warped_forest", x, z)) netherTrees++;
                    if (FarTerrainVegetation.shouldPlaceTree("forest", x, z)) repeatedForestTrees++;
                }
            }
            if (forestTrees <= plainsTrees || oceanTrees != 0 || netherTrees != 0
                    || repeatedForestTrees != forestTrees
                    || !FarTerrainVegetation.isConifer("snowy_taiga")
                    || FarTerrainVegetation.isConifer("birch_forest")
                    || Math.abs(FarTerrainVegetation.jitter(10, 20, 100.0, true)) > 14.0) {
                throw new AssertionError("FarView biome-aware vegetation placement policy failed.");
            }

            int grass = FarTerrainMaterial.colorFor("plains", 90, 63,
                    0xFF70B050, 0xFF3F76E4, 120, -80);
            int desert = FarTerrainMaterial.colorFor("desert", 90, 63,
                    0xFF70B050, 0xFF3F76E4, 120, -80);
            int snowy = FarTerrainMaterial.colorFor("snowy_plains", 110, 63,
                    0xFF70B050, 0xFF3F76E4, 120, -80);
            int badlands = FarTerrainMaterial.colorFor("badlands", 110, 63,
                    0xFF70B050, 0xFF3F76E4, 120, -80);
            int ocean = FarTerrainMaterial.colorFor("deep_ocean", 20, 63,
                    0xFF70B050, 0xFF3F76E4, 120, -80);
            if (grass == desert || grass == snowy || desert == badlands
                    || ocean == grass || (grass >>> 24) != 0xFF
                    || (desert >>> 24) != 0xFF || (snowy >>> 24) != 0xFF
                    || (badlands >>> 24) != 0xFF || (ocean >>> 24) != 0xFF) {
                throw new AssertionError("FarView biome material palette collapsed distinct Minecraft surfaces.");
            }
            if (grass != FarTerrainMaterial.colorFor("plains", 90, 63,
                    0xFF70B050, 0xFF3F76E4, 120, -80)) {
                throw new AssertionError("FarView surface variation must be deterministic.");
            }

            if (FarTerrainLodMath.shouldRebuildPlan(true,
                    100, -100, 103, -98, 32, 32, 16, 16, 512, 512)) {
                throw new AssertionError("FarView rebuilt an unchanged plan after sub-threshold movement.");
            }
            if (!FarTerrainLodMath.shouldRebuildPlan(true,
                    100, -100, 104, -100, 32, 32, 16, 16, 512, 512)
                    || !FarTerrainLodMath.shouldRebuildPlan(true,
                    100, -100, 100, -104, 32, 32, 16, 16, 512, 512)) {
                throw new AssertionError("FarView did not invalidate a plan after four chunks of movement.");
            }
            if (!FarTerrainLodMath.shouldRebuildPlan(false,
                    100, -100, 100, -100, 32, 32, 16, 16, 512, 512)) {
                throw new AssertionError("FarView did not create its initial tile plan.");
            }
            if (!FarTerrainLodMath.shouldRebuildPlan(true,
                    100, -100, 100, -100, 32, 16, 16, 16, 512, 512)
                    || !FarTerrainLodMath.shouldRebuildPlan(true,
                    100, -100, 100, -100, 32, 32, 16, 24, 512, 512)
                    || !FarTerrainLodMath.shouldRebuildPlan(true,
                    100, -100, 100, -100, 32, 32, 16, 16, 512, 256)) {
                throw new AssertionError("FarView did not invalidate a plan after topology settings changed.");
            }

            double nearest = FarTerrainLodMath.distanceToRectangleSquared(
                    0.0, 0.0, 3.0, 4.0, 13.0, 14.0);
            if (nearest != 25.0) {
                throw new AssertionError("Squared nearest-rectangle distance is incorrect: " + nearest);
            }
            double inside = FarTerrainLodMath.distanceToRectangleSquared(
                    8.0, 9.0, 3.0, 4.0, 13.0, 14.0);
            if (inside != 0.0) {
                throw new AssertionError("A point inside a tile must have zero rectangle distance: " + inside);
            }
            double farthest = FarTerrainLodMath.farthestCornerDistanceSquared(
                    0.0, 0.0, 3.0, 4.0, 13.0, 14.0);
            if (farthest != 365.0) {
                throw new AssertionError("Squared farthest-corner distance is incorrect: " + farthest);
            }

            if (!FarTerrainLodMath.isEntireTileInsideInnerRadius(99.0, 100.0)
                    || FarTerrainLodMath.isEntireTileInsideInnerRadius(101.0, 100.0)) {
                throw new AssertionError("Inner-radius tile rejection did not respect its conservative bound.");
            }
            if (!FarTerrainLodMath.isEntireTileInsideRenderBand(100.0, 400.0, 100.0, 400.0)
                    || FarTerrainLodMath.isEntireTileInsideRenderBand(99.0, 400.0, 100.0, 400.0)
                    || FarTerrainLodMath.isEntireTileInsideRenderBand(100.0, 401.0, 100.0, 400.0)) {
                throw new AssertionError("Visible-band tile fast path crossed a render-distance boundary.");
            }

            if (!FarTerrainLodMath.isWorkObsolete(3L, 4L, true)
                    || !FarTerrainLodMath.isWorkObsolete(4L, 4L, false)
                    || FarTerrainLodMath.isWorkObsolete(4L, 4L, true)) {
                throw new AssertionError("FarView queued-job validity did not respect world revision and desired tiles.");
            }

            if (FarTerrainLodMath.workerBackoffMillis(0.0, 0.0, 120) != 0
                    || FarTerrainLodMath.workerBackoffMillis(10.0, 10.0, 120) != 0
                    || FarTerrainLodMath.workerBackoffMillis(17.0, 10.0, 75) != 8
                    || FarTerrainLodMath.workerBackoffMillis(24.0, 10.0, 75) != 20
                    || FarTerrainLodMath.workerBackoffMillis(10.0, 42.0, 120) != 40
                    || FarTerrainLodMath.workerBackoffMillis(10.0, 10.0, 40) != 20
                    || FarTerrainLodMath.workerBackoffMillis(10.0, 10.0, 25) != 40) {
                throw new AssertionError("FarView worker backoff did not follow the measured client load tiers.");
            }

            if (FarTerrainLodMath.isOutsideHorizontalViewCone(10.0, 0.0, 1.0, 0.0, 0.0)
                    || !FarTerrainLodMath.isOutsideHorizontalViewCone(-10.0, 0.0, 1.0, 0.0, 0.0)
                    || !FarTerrainLodMath.isOutsideHorizontalViewCone(0.0, 10.0, 1.0, 0.0, 0.0)
                    || FarTerrainLodMath.isOutsideHorizontalViewCone(0.0, 10.0, 1.0, 0.0, 100.0)
                    || FarTerrainLodMath.isOutsideHorizontalViewCone(0.5, 0.5, 1.0, 0.0, 0.0)) {
                throw new AssertionError("FarView conservative horizontal view-cone culling failed boundary cases.");
            }

            double[] viewConeRadii = {0.0, 16.0, 128.0, 512.0, 4096.0};
            double baseViewAngle = Math.toRadians(68.0);
            for (int direction = 0; direction < 16; direction++) {
                double angle = direction * (Math.PI / 8.0);
                double forwardX = Math.cos(angle);
                double forwardZ = Math.sin(angle);
                for (int dx = -32; dx <= 32; dx += 4) {
                    for (int dz = -32; dz <= 32; dz += 4) {
                        double distanceSquared = (double) dx * dx + (double) dz * dz;
                        if (distanceSquared <= 1.0) continue;
                        double distance = Math.sqrt(distanceSquared);
                        double projection = (dx * forwardX + dz * forwardZ) / distance;
                        for (double radius : viewConeRadii) {
                            boolean referenceCull = projection
                                    < Math.cos(baseViewAngle + Math.atan2(radius, distance));
                            boolean actualCull = FarTerrainLodMath.isOutsideHorizontalViewCone(
                                    dx, dz, forwardX, forwardZ, radius);
                            if (actualCull && !referenceCull) {
                                throw new AssertionError("FarView view-cone helper culled a tile retained by "
                                        + "the original angular test: dx=" + dx + ", dz=" + dz
                                        + ", radius=" + radius + ", direction=" + direction);
                            }
                        }
                    }
                }
            }

            int[][] darkeningCases = {
                    {0xFFFFFFFF, 0xFF7F7F7F},
                    {0xFF010203, 0xFF000101},
                    {0xFF00FE80, 0xFF007F40},
                    {0xFF808080, 0xFF404040},
                    {0xFFABCDEF, 0xFF556677}
            };
            for (int[] colorCase : darkeningCases) {
                int actual = FarTerrainLodMath.darkenOpaqueArgb(colorCase[0]);
                if (actual != colorCase[1]) {
                    throw new AssertionError("FarView packed skirt darkening mismatch: expected 0x"
                            + Integer.toHexString(colorCase[1]) + ", got 0x" + Integer.toHexString(actual));
                }
            }

            Matrix4f vertexTransform = new Matrix4f()
                    .translation(13.0f, -7.0f, 21.0f)
                    .rotateY(0.37f)
                    .scale(1.25f);
            Vector3f reusablePosition = new Vector3f();
            float[][] vertexPositions = {
                    {0.0f, 0.0f, 0.0f},
                    {128.0f, 64.0f, -256.0f},
                    {-30_000_000.0f, 320.0f, 30_000_000.0f},
                    {-0.5f, -64.0f, 0.25f}
            };
            for (float[] position : vertexPositions) {
                Vector3f expectedPosition = new Vector3f(position[0], position[1], position[2]);
                vertexTransform.transformPosition(expectedPosition);
                reusablePosition.set(position[0], position[1], position[2]);
                vertexTransform.transformPosition(reusablePosition);
                if (Math.abs(expectedPosition.x - reusablePosition.x) > 0.001f
                        || Math.abs(expectedPosition.y - reusablePosition.y) > 0.001f
                        || Math.abs(expectedPosition.z - reusablePosition.z) > 0.001f) {
                    throw new AssertionError("Reusing FarView's vertex-transform scratch changed transformed coordinates.");
                }
            }

            int[] waterHeights = {
                    0, 0, 100,
                    0, 0, 100,
                    100, 100, 100
            };
            long[] waterMask = FarTerrainLodMath.createWaterCellMask(
                    waterHeights, 2, 50, true);
            if (!FarTerrainLodMath.isWaterCell(waterMask, 0)
                    || FarTerrainLodMath.isWaterCell(waterMask, 1)
                    || FarTerrainLodMath.isWaterCell(waterMask, 2)
                    || FarTerrainLodMath.isWaterCell(waterMask, 3)) {
                throw new AssertionError("FarView water-cell mask disagreed with the four-corner sea-level rule.");
            }
            long[] disabledWaterMask = FarTerrainLodMath.createWaterCellMask(
                    waterHeights, 2, 50, false);
            if (FarTerrainLodMath.isWaterCell(disabledWaterMask, 0)) {
                throw new AssertionError("FarView water mask emitted water in a dimension with water disabled.");
            }

            int[] largeWaterHeights = new int[100];
            largeWaterHeights[99] = 10;
            long[] largeWaterMask = FarTerrainLodMath.createWaterCellMask(
                    largeWaterHeights, 9, 10, true);
            if (!FarTerrainLodMath.isWaterCell(largeWaterMask, 63)
                    || !FarTerrainLodMath.isWaterCell(largeWaterMask, 64)
                    || FarTerrainLodMath.isWaterCell(largeWaterMask, 80)
                    || largeWaterMask.length != 2) {
                throw new AssertionError("FarView water mask failed across a packed 64-cell word boundary.");
            }
            if (FarTerrainLodMath.isWaterCell(largeWaterMask, -1)
                    || FarTerrainLodMath.isWaterCell(largeWaterMask, 81)) {
                throw new AssertionError("FarView water mask accepted an out-of-range cell index.");
            }
            try {
                FarTerrainLodMath.createWaterCellMask(new int[4], 2, 10, true);
                throw new AssertionError("FarView water mask accepted a height grid with the wrong dimensions.");
            } catch (IllegalArgumentException expected) {
                // Invalid source grids are rejected before bit indexing.
            }
            try {
                FarTerrainLodMath.createWaterCellMask(new int[4_356], 65, 10, true);
                throw new AssertionError("FarView water mask accepted a resolution above the renderer's limit.");
            } catch (IllegalArgumentException expected) {
                // Renderer tile resolutions are capped at 64.
            }

            int[] expectedSampleCoordinates = {100, 103, 105, 108, 110};
            for (int index = 0; index < expectedSampleCoordinates.length; index++) {
                int actual = FarTerrainLodMath.sampleWorldCoordinate(100, 10, index, 4);
                if (actual != expectedSampleCoordinates[index]) {
                    throw new AssertionError("FarView sample coordinate mismatch at index "
                            + index + ": expected " + expectedSampleCoordinates[index] + ", got " + actual);
                }
            }
            if (FarTerrainLodMath.sampleWorldCoordinate(-100, 10, 4, 4) != -90) {
                throw new AssertionError("FarView sample coordinates did not preserve negative world origins.");
            }

            if (FarTerrainLodMath.adjustDrawBudget(36_000, 1.9, 12_000, 96_000) != 38_000
                    || FarTerrainLodMath.adjustDrawBudget(36_000, 2.0, 12_000, 96_000) != 36_000
                    || FarTerrainLodMath.adjustDrawBudget(36_000, 4.0, 12_000, 96_000) != 36_000
                    || FarTerrainLodMath.adjustDrawBudget(36_000, 4.1, 12_000, 96_000) != 30_600
                    || FarTerrainLodMath.adjustDrawBudget(12_000, 8.0, 12_000, 96_000) != 12_000
                    || FarTerrainLodMath.adjustDrawBudget(96_000, 1.0, 12_000, 96_000) != 96_000
                    || FarTerrainLodMath.adjustDrawBudget(40_000, Double.NaN, 12_000, 96_000) != 40_000) {
                throw new AssertionError("FarView adaptive draw budget exceeded its bounded response policy.");
            }

            int[] expectedSizes = {8, 16, 32, 64, 128, 256, 512};
            double[] distances = {63.0, 64.0, 128.0, 256.0, 512.0, 1024.0, 1536.0};
            for (int index = 0; index < distances.length; index++) {
                double distanceSquared = distances[index] * distances[index];
                int actual = FarTerrainLodMath.desiredTileSizeForDistanceSquared(distanceSquared);
                if (actual != expectedSizes[index]) {
                    throw new AssertionError("FarView LOD threshold mismatch at " + distances[index]
                            + " chunks: expected " + expectedSizes[index] + ", got " + actual);
                }
            }
        });
    }

    private static void verifyChatTimestampDecoration(ClientGameTestContext context) {
        context.runOnClient(client -> {
            String originalFormat = ChatTimestampsFeature.getFormatLabel();
            Component original = Component.literal("Vanta timestamp probe");
            try {
                ChatTimestampsFeature.setFormat("24-hour");
                String twentyFourHour = ChatTimestampsFeature.decorateMessage(original).getString();
                if (!twentyFourHour.matches("\\[\\d{2}:\\d{2}\\] Vanta timestamp probe")) {
                    throw new AssertionError("24-hour timestamps were not attached to the message: "
                            + twentyFourHour);
                }

                ChatTimestampsFeature.setFormat("24-hour with seconds");
                String withSeconds = ChatTimestampsFeature.decorateMessage(original).getString();
                if (!withSeconds.matches("\\[\\d{2}:\\d{2}:\\d{2}\\] Vanta timestamp probe")) {
                    throw new AssertionError("Second-resolution timestamps were not formatted correctly: "
                            + withSeconds);
                }

                ChatTimestampsFeature.setFormat("12-hour");
                String twelveHour = ChatTimestampsFeature.decorateMessage(original).getString();
                if (!twelveHour.matches("\\[\\d{1,2}:\\d{2} (AM|PM)\\] Vanta timestamp probe")) {
                    throw new AssertionError("12-hour timestamps were not formatted correctly: " + twelveHour);
                }

                if (!"Vanta timestamp probe".equals(original.getString())) {
                    throw new AssertionError("Timestamp decoration mutated the original server message.");
                }
            } finally {
                ChatTimestampsFeature.setFormat(originalFormat);
            }
        });
    }

    private static void verifyChatTools(ClientGameTestContext context) {
        context.runOnClient(client -> {
            boolean wasEnabled = ChatToolsFeature.INSTANCE.isEnabled();
            ChatToolsFeature.INSTANCE.setEnabled(true);
            ChatLog.clear();
            try {
                var chat = client.gui.getChat();
                chat.addMessage(Component.literal("Vanta chat probe alpha"));
                chat.addMessage(Component.literal("Vanta chat probe alpha"));
                chat.addMessage(Component.literal("Vanta chat probe alpha"));
                chat.addMessage(Component.literal("Vanta chat probe beta"));
                chat.addMessage(Component.literal("Something else entirely"));

                List<ChatLog.Entry> all = ChatLog.search("", 50);
                if (all.size() != 3 || !"Something else entirely".equals(all.get(0).text())) {
                    throw new AssertionError("Chat log should hold three distinct lines, newest first: " + all.size());
                }
                List<ChatLog.Entry> alpha = ChatLog.search("PROBE alpha", 50);
                if (alpha.size() != 1 || alpha.get(0).repeats() != 3) {
                    throw new AssertionError("Three identical lines should merge into one entry with three repeats.");
                }
                if (ChatLog.search("/probe (alpha|beta)$/", 50).size() != 2) {
                    throw new AssertionError("A /regex/ query should match both probe lines.");
                }
                if (!ChatLog.search("/(unclosed/", 50).isEmpty() || !ChatLog.isInvalidPattern("/(unclosed/")) {
                    throw new AssertionError("An invalid regular expression must match nothing and be reported.");
                }
                if (ChatLog.isInvalidPattern("plain text") || ChatLog.isInvalidPattern("/")) {
                    throw new AssertionError("Plain queries are never regular expressions.");
                }
                if (ChatLog.search("", 2).size() != 2) {
                    throw new AssertionError("Search must honour its result limit.");
                }
                if (ChatToolsFeature.historyLines() != ChatToolsFeature.getConfiguredHistoryLines()) {
                    throw new AssertionError("An enabled Chat Tools feature must use the configured history size.");
                }
                ChatToolsFeature.INSTANCE.setEnabled(false);
                if (ChatToolsFeature.historyLines() != ChatToolsFeature.MIN_HISTORY) {
                    throw new AssertionError("A disabled Chat Tools feature must keep vanilla's 100 lines.");
                }
            } finally {
                ChatToolsFeature.INSTANCE.setEnabled(wasEnabled);
                ChatLog.clear();
            }
        });
    }

    private static void verifyPlayTime(ClientGameTestContext context) {
        context.runOnClient(client -> {
            java.time.LocalDate today = java.time.LocalDate.of(2026, 12, 18);
            PlayTime time = new PlayTime();
            time.add(today, PlayTime.worldKey("Survival"), 3600);
            time.add(today.minusDays(1), PlayTime.serverKey("Hypixel"), 1800);
            time.add(today.minusDays(6), PlayTime.worldKey("Survival"), 600);
            time.add(today.minusDays(7), PlayTime.worldKey("Survival"), 9999);
            time.add(today, PlayTime.worldKey("Survival"), -50);
            if (time.lastDaysTotal(today, 7) != 6000L) {
                throw new AssertionError("A week must cover today and the six days before it: " + time.lastDaysTotal(today, 7));
            }
            long[] days = time.lastDays(today, 7);
            if (days[6] != 3600L || days[5] != 1800L || days[0] != 600L) {
                throw new AssertionError("Days must run oldest first: " + java.util.Arrays.toString(days));
            }
            var top = time.topPlaces(today, 7, 5);
            if (top.size() != 2 || !top.get(0).name().equals("Survival") || top.get(0).server()
                    || top.get(0).seconds() != 4200L || !top.get(1).server()) {
                throw new AssertionError("Top places are wrong: " + top);
            }
            if (!PlayTime.format(12_000).equals("3h 20m") || !PlayTime.format(45 * 60).equals("45m")
                    || !PlayTime.format(30).equals("under a minute")) {
                throw new AssertionError("Play time must format as hours and minutes.");
            }
            try {
                java.nio.file.Path file = java.nio.file.Files.createTempFile("vanta-play-time", ".json");
                time.save(file);
                PlayTime loaded = PlayTime.load(file);
                if (loaded.lastDaysTotal(today, 7) != 6000L) throw new AssertionError("Saved play time must load back.");
                java.nio.file.Files.writeString(file, "{ not json");
                if (PlayTime.load(file).lastDaysTotal(today, 7) != 0L) throw new AssertionError("A damaged file must start empty.");
                java.nio.file.Files.deleteIfExists(file);
            } catch (java.io.IOException error) {
                throw new AssertionError("Play time file round trip failed.", error);
            }
            time.prune(today.plusDays(PlayTime.KEEP_DAYS + 1L));
            if (time.secondsOn(today) != 0L) throw new AssertionError("Days older than the history limit must be dropped.");

            // Leave a believable week behind so the title screen and Statistics page screenshots show it.
            PlayTime shared = PlayTime.get();
            java.time.LocalDate now = java.time.LocalDate.now();
            long[] minutes = {35, 90, 0, 120, 45, 75, 105};
            for (int i = 0; i < 7; i++) {
                if (minutes[i] > 0) shared.add(now.minusDays(6L - i), i % 2 == 0 ? PlayTime.worldKey("Survival World") : PlayTime.serverKey("Hypixel"), minutes[i] * 60L);
            }
        });
    }

    private static void verifyFullbrightPersistence(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var feature = name.vantaclient.client.feature.FullbrightFeature.INSTANCE;
            boolean before = feature.isEnabled();
            try {
                // A restart: the saved config says "on" while the feature starts switched off.
                feature.setEnabled(false);
                DropperUtilsConfig.get().fullbright = true;
                feature.loadConfig();
                if (!feature.isEnabled()) throw new AssertionError("Fullbright must come back on after loading a saved \"on\".");
                DropperUtilsConfig.get().fullbright = false;
                feature.loadConfig();
                if (feature.isEnabled()) throw new AssertionError("Fullbright must come back off after loading a saved \"off\".");
            } finally {
                feature.setEnabled(before);
                feature.saveConfig();
            }
        });
    }

    private static void verifyFpsAdvisor(ClientGameTestContext context) {
        context.runOnClient(client -> {
            int n = FpsAdvisor.WINDOW_SECONDS;
            int[] slow = new int[n];
            java.util.Arrays.fill(slow, 30);
            int[] smooth = new int[n];
            java.util.Arrays.fill(smooth, 144);
            int[] oneStutter = new int[n];
            java.util.Arrays.fill(oneStutter, 120);
            for (int i = 0; i < 20; i++) oneStutter[i] = 5;
            if (!FpsAdvisor.sustainedLow(slow)) throw new AssertionError("A steady 30 FPS must count as low.");
            if (FpsAdvisor.sustainedLow(smooth)) throw new AssertionError("144 FPS is not low.");
            if (FpsAdvisor.sustainedLow(oneStutter)) throw new AssertionError("One stutter in a smooth session is not low.");
            if (FpsAdvisor.sustainedLow(new int[n - 1])) throw new AssertionError("A short window must never trigger.");
            long now = 10L * FpsAdvisor.NOTICE_INTERVAL_MILLIS;
            if (!FpsAdvisor.shouldNotify(true, 16, 260, false, now, 0L)) throw new AssertionError("Low frames should be reported.");
            if (FpsAdvisor.shouldNotify(true, 16, 260, true, now, 0L)) throw new AssertionError("Muted advice must stay quiet.");
            if (FpsAdvisor.shouldNotify(true, 8, 260, false, now, 0L)) throw new AssertionError("A lean view distance gains nothing from the preset.");
            if (FpsAdvisor.shouldNotify(true, 16, 30, false, now, 0L)) throw new AssertionError("A frame cap under 60 explains the low frames.");
            if (FpsAdvisor.shouldNotify(true, 16, 260, false, now, now - 1000L)) throw new AssertionError("Advice must wait a week.");
            if (!FpsAdvisor.shouldNotify(true, 16, 260, false, now, now - FpsAdvisor.NOTICE_INTERVAL_MILLIS)) {
                throw new AssertionError("Advice may repeat after a week.");
            }
            FpsAdvisor.reset();
            for (int i = 0; i < n - 1; i++) FpsAdvisor.record(30);
            if (FpsAdvisor.window() != null) throw new AssertionError("The window must not report before it is full.");
            FpsAdvisor.record(30);
            if (!FpsAdvisor.sustainedLow(FpsAdvisor.window()) || FpsAdvisor.average(FpsAdvisor.window()) != 30) {
                throw new AssertionError("A full window of 30 FPS must be low with an average of 30.");
            }
            FpsAdvisor.reset();
            if (FpsAdvisor.window() != null) throw new AssertionError("Reset must empty the window.");
        });
    }

    /** Only the icon may use the tag font; a name or space inheriting it renders as missing-glyph boxes. */
    private static void verifyPresenceIconStyle() {
        net.minecraft.network.chat.Component named = name.vantaclient.client.social.VantaPresence
                .withIcon(net.minecraft.network.chat.Component.literal("Steve"));
        java.util.List<String> tagged = new java.util.ArrayList<>();
        java.util.List<String> plain = new java.util.ArrayList<>();
        named.visit((style, text) -> {
            boolean tag = style.getFont() instanceof net.minecraft.network.chat.FontDescription.Resource resource
                    && resource.id().getPath().equals("tag");
            (tag ? tagged : plain).add(text);
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        if (!tagged.equals(java.util.List.of("\uE000")) || !String.join("", plain).equals(" Steve")) {
            throw new AssertionError("Vanta tag font leaked past the icon: tagged=" + tagged + " plain=" + plain);
        }
    }

    private static void verifyServerFolders(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var folders = new java.util.HashMap<String, String>();
            var order = new java.util.ArrayList<String>();
            if (!ServerFolders.normalize(" Play.Example.NET.:25565 ").equals("play.example.net")) {
                throw new AssertionError("Addresses must normalize to lower case without the default port.");
            }
            ServerFolders.assign(folders, order, "a.example.net", "  Survival  ");
            ServerFolders.assign(folders, order, "B.example.net:25565", "survival");
            ServerFolders.assign(folders, order, "c.example.net", "Minigames");
            if (order.size() != 2 || !order.get(0).equals("Survival") || ServerFolders.count(folders, "Survival") != 2) {
                throw new AssertionError("Folder names must be reused case-insensitively: " + order + " " + folders);
            }
            if (!ServerFolders.folderOf(folders, "b.example.net").equals("Survival")) {
                throw new AssertionError("The default port must not create a second server.");
            }
            ServerFolders.assign(folders, order, "z".repeat(40) + ".net", "x".repeat(60));
            if (order.get(order.size() - 1).length() != ServerFolders.MAX_NAME) {
                throw new AssertionError("Folder names must be cut to " + ServerFolders.MAX_NAME + " characters.");
            }
            ServerFolders.delete(folders, order, "x".repeat(ServerFolders.MAX_NAME));
            if (!ServerFolders.rename(folders, order, "Minigames", "Survival") || order.size() != 1
                    || ServerFolders.count(folders, "Survival") != 3) {
                throw new AssertionError("Renaming onto an existing folder must merge them: " + order + " " + folders);
            }
            ServerFolders.create(order, "Friends");
            if (!ServerFolders.move(order, "Friends", -1) || !order.get(0).equals("Friends")) {
                throw new AssertionError("Folders must be movable.");
            }
            var items = new java.util.ArrayList<>(java.util.List.of("a.example.net", "loose.net", "c.example.net"));
            var groups = ServerFolders.group(items, item -> item, folders, order);
            if (groups.size() != 3 || !groups.get(0).items().isEmpty() || groups.get(1).items().size() != 2
                    || !groups.get(2).folder().isEmpty() || !groups.get(2).items().get(0).equals("loose.net")) {
                throw new AssertionError("Grouping must keep empty folders, folder order and put loose servers last: " + groups);
            }
            var joined = new java.util.HashMap<String, Long>();
            ServerFolders.recordJoin(joined, "C.example.net", 50L);
            ServerFolders.recordJoin(joined, "a.example.net", 10L);
            ServerFolders.sortByRecent(items, item -> item, joined);
            if (!items.equals(java.util.List.of("c.example.net", "a.example.net", "loose.net"))) {
                throw new AssertionError("Recent must list the newest join first and unjoined servers last: " + items);
            }
            ServerFolders.delete(folders, order, "Survival");
            if (!folders.isEmpty()) throw new AssertionError("Deleting a folder must free its servers.");
        });
    }

    private static void captureServerFolders(ClientGameTestContext context, String viewportLabel) {
        var preferences = name.vantaclient.client.config.VantaClientPreferences.get();
        var servers = context.computeOnClient(client -> {
            net.minecraft.client.multiplayer.ServerList list = new net.minecraft.client.multiplayer.ServerList(client);
            list.load();
            String[][] seed = {
                    {"Hypixel", "mc.hypixel.example.invalid", "Survival"},
                    {"Skyblock Realm", "sky.example.invalid", "Survival"},
                    {"Bedwars Arena", "bed.example.invalid", "Minigames"},
                    {"Friends SMP", "smp.example.invalid", ""},
            };
            java.util.List<net.minecraft.client.multiplayer.ServerData> added = new java.util.ArrayList<>();
            for (String[] entry : seed) {
                net.minecraft.client.multiplayer.ServerData data = new net.minecraft.client.multiplayer.ServerData(
                        entry[0], entry[1], net.minecraft.client.multiplayer.ServerData.Type.OTHER);
                list.add(data, false);
                added.add(data);
                ServerFolders.assign(preferences.serverFolders, preferences.serverFolderOrder, entry[1], entry[2]);
            }
            list.save();
            return added;
        });
        try {
            captureReplacementScreen(context, "vanta-server-folders-" + viewportLabel, false);
            VantaServersScreen screen = context.computeOnClient(client -> new VantaServersScreen(client.screen));
            context.setScreen(() -> screen);
            context.waitForScreen(VantaServersScreen.class);
            context.runOnClient(client -> screen.showFolderPanelForTest());
            context.waitTicks(12);
            assertScreenshot(context.takeScreenshot("vanta-server-folders-manage-" + viewportLabel));
        } finally {
            context.runOnClient(client -> {
                net.minecraft.client.multiplayer.ServerList list = new net.minecraft.client.multiplayer.ServerList(client);
                list.load();
                for (net.minecraft.client.multiplayer.ServerData data : servers) {
                    for (int i = list.size() - 1; i >= 0; i--) {
                        if (list.get(i).ip.equals(data.ip)) list.remove(list.get(i));
                    }
                }
                list.save();
                preferences.serverFolders.clear();
                preferences.serverFolderOrder.clear();
                preferences.serverFolderFilter = "";
            });
        }
    }

    private static void verifyMemoryAdvisor(ClientGameTestContext context) {
        context.runOnClient(client -> {
            MemoryAdvisor.Advice healthy = MemoryAdvisor.evaluate(new MemoryAdvisor.Reading(4096, 1200, 0.01, 16384, 8000));
            if (healthy.kind() != MemoryAdvisor.Kind.HEALTHY) throw new AssertionError("Light use must be healthy.");

            MemoryAdvisor.Advice starved = MemoryAdvisor.evaluate(new MemoryAdvisor.Reading(4096, 3600, 0.02, 16384, 8000));
            if (starved.kind() != MemoryAdvisor.Kind.RAISE_HEAP || starved.recommendedHeapMb() != 8192) {
                throw new AssertionError("A nearly full heap should advise 8 GB, got " + starved);
            }
            MemoryAdvisor.Advice gcBound = MemoryAdvisor.evaluate(new MemoryAdvisor.Reading(4096, 2400, 0.12, 16384, 8000));
            if (gcBound.kind() != MemoryAdvisor.Kind.RAISE_HEAP) {
                throw new AssertionError("Heavy garbage collection on a half-full heap should advise more memory.");
            }
            MemoryAdvisor.Advice noRoom = MemoryAdvisor.evaluate(new MemoryAdvisor.Reading(4096, 3600, 0.02, 5000, 800));
            if (noRoom.kind() != MemoryAdvisor.Kind.LOWER_DEMAND || noRoom.recommendedHeapMb() != 0) {
                throw new AssertionError("A full heap on a computer with nothing spare must not advise raising it.");
            }
            MemoryAdvisor.Advice lowSystem = MemoryAdvisor.evaluate(new MemoryAdvisor.Reading(4096, 1000, 0.01, 16384, 500));
            if (lowSystem.kind() != MemoryAdvisor.Kind.FREE_SYSTEM_MEMORY) {
                throw new AssertionError("Under 1 GB of free system memory should be reported.");
            }
            MemoryAdvisor.Advice oversized = MemoryAdvisor.evaluate(new MemoryAdvisor.Reading(16384, 3000, 0.01, 32768, 20000));
            if (oversized.kind() != MemoryAdvisor.Kind.LOWER_HEAP || oversized.recommendedHeapMb() != 9216) {
                throw new AssertionError("A large, barely used heap should advise 9 GB, got " + oversized);
            }
            if (MemoryAdvisor.safeHeapMb(0) != 16384 || MemoryAdvisor.safeHeapMb(8192) != 4096) {
                throw new AssertionError("Safe heap sizes are wrong.");
            }
            if (!"4 GB".equals(MemoryAdvisor.formatGb(4096)) || !"1.5 GB".equals(MemoryAdvisor.formatGb(1536))) {
                throw new AssertionError("Gigabyte formatting is wrong.");
            }

            long day = 24L * 60L * 60L * 1000L;
            if (MemoryAdvisor.shouldNotify(starved, 1, false, 10 * day, 0L)) {
                throw new AssertionError("One bad window must not notify.");
            }
            if (!MemoryAdvisor.shouldNotify(starved, 2, false, 10 * day, 0L)) {
                throw new AssertionError("Two bad windows and no earlier notice must notify.");
            }
            if (MemoryAdvisor.shouldNotify(starved, 5, false, 10 * day, 9 * day)) {
                throw new AssertionError("A notice must not repeat within two days.");
            }
            if (!MemoryAdvisor.shouldNotify(starved, 5, false, 12 * day, 9 * day)) {
                throw new AssertionError("A notice may repeat after two days.");
            }
            if (MemoryAdvisor.shouldNotify(starved, 5, true, 12 * day, 0L)
                    || MemoryAdvisor.shouldNotify(healthy, 5, false, 12 * day, 0L)) {
                throw new AssertionError("Muted or healthy advice must never notify.");
            }

            MemoryAdvisor.resetForTests();
            long start = 1_000_000L;
            MemoryAdvisor.sample(start);
            if (MemoryAdvisor.latestReading() != null) throw new AssertionError("No reading exists before a window ends.");
            MemoryAdvisor.sample(start + MemoryAdvisor.WINDOW_MILLIS + 1);
            MemoryAdvisor.Reading reading = MemoryAdvisor.latestReading();
            if (reading == null || reading.maxHeapMb() <= 0 || reading.liveSetMb() <= 0 || reading.gcShare() < 0.0) {
                throw new AssertionError("A finished window must produce a sensible reading: " + reading);
            }
            MemoryAdvisor.resetForTests();

            if (VantaSetupScreen.recommend(30, 8192) != VantaSetupScreen.Preset.PERFORMANCE
                    || VantaSetupScreen.recommend(70, 8192) != VantaSetupScreen.Preset.BALANCED
                    || VantaSetupScreen.recommend(200, 8192) != VantaSetupScreen.Preset.QUALITY
                    || VantaSetupScreen.recommend(200, 2500) != VantaSetupScreen.Preset.BALANCED
                    || VantaSetupScreen.recommend(200, 1500) != VantaSetupScreen.Preset.PERFORMANCE) {
                throw new AssertionError("Preset recommendation does not follow frame rate and memory.");
            }
            if (VantaSetupScreen.Preset.QUALITY.renderDistanceFor(2500) != 10
                    || VantaSetupScreen.Preset.QUALITY.renderDistanceFor(8192) != 18) {
                throw new AssertionError("Render distance must be capped when memory is short.");
            }

            String sentence = "Give Minecraft more memory because it keeps running out of heap space";
            List<String> lines = MenuText.wrap(client.font, sentence, 140, MenuTheme.FONT_UI, 2);
            if (lines.isEmpty() || lines.size() > 2) throw new AssertionError("Wrapping must respect the line limit.");
            for (String line : lines) {
                if (MenuTheme.width(client.font, line, MenuTheme.FONT_UI) > 140) {
                    throw new AssertionError("A wrapped line is wider than the limit: " + line);
                }
            }
        });
    }

    private static void captureSetupWizard(ClientGameTestContext context, String viewportLabel) {
        VantaSetupScreen wizard = context.computeOnClient(client -> new VantaSetupScreen(null));
        context.setScreen(() -> wizard);
        context.waitForScreen(VantaSetupScreen.class);
        for (int step = 0; step < 4; step++) {
            final int shown = step;
            context.runOnClient(client -> {
                wizard.setMeasuredFpsForTest(144);
                wizard.showStep(shown);
            });
            context.waitTicks(3);
            assertScreenshot(context.takeScreenshot("vanta-setup-step" + step + "-" + viewportLabel));
        }

        // Finishing applies the preset to the real options and records that setup is done.
        context.runOnClient(client -> {
            Options options = client.options;
            int renderBefore = options.renderDistance().get();
            int simulationBefore = options.simulationDistance().get();
            boolean doneBefore = VantaClientPreferences.get().setupDone;
            boolean hadProfiles = !ProfileManager.list().isEmpty();
            try {
                wizard.finish();
                VantaSetupScreen.Preset applied = VantaSetupScreen.recommend(144, MemoryAdvisor.heapNowMb()[1]);
                int expected = applied.renderDistanceFor(MemoryAdvisor.heapNowMb()[1]);
                if (options.renderDistance().get() != expected) {
                    throw new AssertionError("Finishing setup did not apply the preset's render distance: "
                            + options.renderDistance().get() + " instead of " + expected);
                }
                if (!VantaClientPreferences.get().setupDone) {
                    throw new AssertionError("Finishing setup must record that setup is done.");
                }
                if (!hadProfiles && ProfileManager.list().stream().noneMatch(p -> "My setup".equals(p.name()))) {
                    throw new AssertionError("Finishing setup on a fresh install must save a profile.");
                }
            } finally {
                options.renderDistance().set(renderBefore);
                options.simulationDistance().set(simulationBefore);
                options.save();
                VantaClientPreferences.get().setupDone = doneBefore;
                VantaClientPreferences.save();
                if (!hadProfiles) {
                    for (ProfileManager.Profile profile : ProfileManager.list()) {
                        if ("My setup".equals(profile.name())) ProfileManager.delete(profile.id());
                    }
                }
            }
        });
    }

    private static void verifyProfileCycling(ClientGameTestContext context) {
        context.runOnClient(client -> {
            String activeBefore = VantaClientPreferences.get().activeProfile;
            ProfileManager.Profile first = ProfileManager.create("Zz cycle probe a");
            ProfileManager.Profile second = ProfileManager.create("Zz cycle probe b");
            try {
                if (first == null || second == null) {
                    throw new AssertionError("Could not create the profile cycling probes.");
                }
                List<ProfileManager.Profile> profiles = ProfileManager.list();
                int a = -1;
                int b = -1;
                for (int i = 0; i < profiles.size(); i++) {
                    if (profiles.get(i).id().equals(first.id())) a = i;
                    if (profiles.get(i).id().equals(second.id())) b = i;
                }
                if (a < 0 || b != a + 1) {
                    throw new AssertionError("The probe profiles should be adjacent in name order.");
                }
                // The second probe is active after create(); cycling forward must move on and wrap.
                ProfileManager.Profile forward = ProfileManager.cycle(1);
                int expectedForward = (b + 1) % profiles.size();
                if (forward == null || !forward.id().equals(profiles.get(expectedForward).id())) {
                    throw new AssertionError("Cycling forward did not apply the next profile.");
                }
                ProfileManager.Profile back = ProfileManager.cycle(-1);
                if (back == null || !back.id().equals(second.id())) {
                    throw new AssertionError("Cycling back did not return to the previous profile.");
                }
                ProfileManager.Profile previous = ProfileManager.cycle(-1);
                if (previous == null || !previous.id().equals(first.id())) {
                    throw new AssertionError("Cycling back again did not apply the earlier probe.");
                }
            } finally {
                if (first != null) ProfileManager.delete(first.id());
                if (second != null) ProfileManager.delete(second.id());
                VantaClientPreferences.get().activeProfile = activeBefore;
                VantaClientPreferences.save();
            }
        });
    }

    private static void captureChatSearch(ClientGameTestContext context, String viewportLabel) {
        context.runOnClient(client -> {
            ChatToolsFeature.INSTANCE.setEnabled(true);
            ChatLog.clear();
            var chat = client.gui.getChat();
            chat.addMessage(Component.literal("Welcome to the server, Dropper!"));
            chat.addMessage(Component.literal("<Alex> anyone want to trade diamonds?"));
            chat.addMessage(Component.literal("<Sam> I have iron to trade"));
            chat.addMessage(Component.literal("You are in combat"));
            chat.addMessage(Component.literal("You are in combat"));
            chat.addMessage(Component.literal("You are in combat"));
            chat.addMessage(Component.literal("<Alex> found a village at 120 64 -300"));
        });
        VantaChatSearchScreen search = context.computeOnClient(client -> new VantaChatSearchScreen(null));
        context.setScreen(() -> search);
        context.waitForScreen(VantaChatSearchScreen.class);
        context.waitTicks(3);
        assertScreenshot(context.takeScreenshot("vanta-chat-search-" + viewportLabel));
        context.runOnClient(client -> ChatLog.clear());
    }

    private static void verifyHudDimensionMeasurementCache(ClientGameTestContext context) {
        context.runOnClient(client -> {
            HudManager.refreshVisibleElements();
            MeasuringHudElement element = new MeasuringHudElement();
            float guiScaleCompensation = HudElement.guiScaleCompensation(client.getWindow().getGuiScale());
            int expectedDefaultWidth = Math.max(1, Math.round(41 * guiScaleCompensation));
            int expectedDefaultHeight = Math.max(1, Math.round(19 * guiScaleCompensation));
            int firstWidth = element.getHitboxWidth();
            int firstHeight = element.getHitboxHeight();
            if (firstWidth != expectedDefaultWidth || firstHeight != expectedDefaultHeight
                    || element.widthCalls != 1 || element.heightCalls != 1) {
                throw new AssertionError("HUD dimensions were not measured exactly once on first access.");
            }

            element.getHitboxWidth();
            element.getHitboxHeight();
            element.getScaledWidth();
            element.getScaledHeight();
            if (element.widthCalls != 1 || element.heightCalls != 1) {
                throw new AssertionError("HUD dimensions were recomputed within the same manager revision.");
            }

            element.setScale(2.0f);
            int expectedScaledWidth = Math.max(1, Math.round(82 * guiScaleCompensation));
            int expectedScaledHeight = Math.max(1, Math.round(38 * guiScaleCompensation));
            if (element.getScaledWidth() != expectedScaledWidth
                    || element.getScaledHeight() != expectedScaledHeight
                    || element.widthCalls != 1 || element.heightCalls != 1) {
                throw new AssertionError("HUD scale changes should reuse raw dimensions and apply scale live.");
            }

            HudManager.refreshVisibleElements();
            if (element.getHitboxWidth() != expectedScaledWidth
                    || element.getHitboxHeight() != expectedScaledHeight
                    || element.widthCalls != 2 || element.heightCalls != 2) {
                throw new AssertionError("HUD dimensions did not refresh after the manager tick revision advanced.");
            }

            ArmorHudElement armor = new ArmorHudElement();
            boolean originalHorizontal = armor.isHorizontal();
            try {
                int originalWidth = armor.getHitboxWidth();
                armor.setHorizontal(!originalHorizontal);
                int changedWidth = armor.getHitboxWidth();
                if (originalWidth == changedWidth) {
                    throw new AssertionError("Armor HUD orientation change did not invalidate its cached dimensions.");
                }
            } finally {
                armor.setHorizontal(originalHorizontal);
            }
        });
    }

    private static final class MeasuringHudElement extends HudElement {
        private int widthCalls;
        private int heightCalls;

        private MeasuringHudElement() {
            super(0.0f, 0.0f);
        }

        @Override
        protected void renderElement(GuiGraphics graphics) {}

        @Override
        public int getWidth() {
            widthCalls++;
            return 41;
        }

        @Override
        public int getHeight() {
            heightCalls++;
            return 19;
        }
    }

    private static void verifyPingHudSnapshotPolicy(ClientGameTestContext context) {
        context.runOnClient(client -> {
            Object world = new Object();
            Object player = new Object();
            Object connection = new Object();
            if (PingHudElement.shouldRefreshPingSnapshot(
                    100L, 100L, world, world, player, player, connection, connection)
                    || !PingHudElement.shouldRefreshPingSnapshot(
                    100L, 101L, world, world, player, player, connection, connection)
                    || !PingHudElement.shouldRefreshPingSnapshot(
                    100L, 100L, world, new Object(), player, player, connection, connection)
                    || !PingHudElement.shouldRefreshPingSnapshot(
                    100L, 100L, world, world, player, new Object(), connection, connection)
                    || !PingHudElement.shouldRefreshPingSnapshot(
                    100L, 100L, world, world, player, player, connection, new Object())
                    || !PingHudElement.shouldRefreshPingSnapshot(
                    101L, 100L, world, world, player, player, connection, connection)) {
                throw new AssertionError("Ping HUD snapshot failed tick, world, player, connection, or rewind invalidation.");
            }
        });
    }

    private static void verifyClickRateSnapshot(ClientGameTestContext context) {
        context.runOnClient(client -> {
            ClickRateTracker.recordLeftClick();
            ClickRateTracker.recordRightClick();
            ClickRateTracker.refreshSnapshot();
            if (ClickRateTracker.getSnapshotLeftCps() < 1
                    || ClickRateTracker.getSnapshotRightCps() < 1) {
                throw new AssertionError("CPS HUD snapshot did not include recent left and right clicks.");
            }
        });
    }

    private static void verifyArmorHudSnapshotPolicy(ClientGameTestContext context) {
        context.runOnClient(client -> {
            Object world = new Object();
            Object player = new Object();
            if (ArmorHudElement.shouldRefreshArmorSnapshot(
                    100L, 100L, world, world, player, player)
                    || !ArmorHudElement.shouldRefreshArmorSnapshot(
                    100L, 101L, world, world, player, player)
                    || !ArmorHudElement.shouldRefreshArmorSnapshot(
                    100L, 100L, world, new Object(), player, player)
                    || !ArmorHudElement.shouldRefreshArmorSnapshot(
                    100L, 100L, world, world, player, new Object())
                    || !ArmorHudElement.shouldRefreshArmorSnapshot(
                    101L, 100L, world, world, player, player)) {
                throw new AssertionError("Armor HUD snapshot failed tick, world, player, or rewind invalidation.");
            }
        });
    }

    private static void verifyTotemCounterSnapshotPolicy(ClientGameTestContext context) {
        context.runOnClient(client -> {
            Object world = new Object();
            Object player = new Object();
            if (TotemCounterHudElement.shouldRefreshInventoryCount(
                    100L, 100L, world, world, player, player)
                    || !TotemCounterHudElement.shouldRefreshInventoryCount(
                    100L, 101L, world, world, player, player)
                    || !TotemCounterHudElement.shouldRefreshInventoryCount(
                    100L, 100L, world, new Object(), player, player)
                    || !TotemCounterHudElement.shouldRefreshInventoryCount(
                    100L, 100L, world, world, player, new Object())) {
                throw new AssertionError("Totem Counter inventory cache failed tick, world, or player invalidation.");
            }
        });
    }

    private static void verifyPotionHudSnapshotPolicy(ClientGameTestContext context) {
        context.runOnClient(client -> {
            Object world = new Object();
            Object player = new Object();
            if (!PotionEffectsHudElement.shouldRefreshSnapshot(Long.MIN_VALUE, 100L)
                    || PotionEffectsHudElement.shouldRefreshSnapshot(100L, 100L)
                    || PotionEffectsHudElement.shouldRefreshSnapshot(100L, 104L)
                    || !PotionEffectsHudElement.shouldRefreshSnapshot(100L, 105L)
                    || !PotionEffectsHudElement.shouldRefreshSnapshot(105L, 104L)
                    || PotionEffectsHudElement.hasSnapshotContextChanged(world, world, player, player)
                    || !PotionEffectsHudElement.hasSnapshotContextChanged(
                    world, new Object(), player, player)
                    || !PotionEffectsHudElement.hasSnapshotContextChanged(
                    world, world, player, new Object())) {
                throw new AssertionError("Potion HUD snapshot refresh policy mishandled cadence, rewinds, or world/player changes.");
            }
        });
    }

    private static void verifyHudVisibilitySnapshot(ClientGameTestContext context) {
        context.runOnClient(client -> {
            HudManager.init();
            boolean originalEditorEnabled = HudEditorFeature.INSTANCE.isEnabled();
            boolean originalVanillaFeature = name.vantaclient.client.feature.VanillaHudFeature.INSTANCE.isEnabled();
            List<VanillaHudElement> vanillaPlacedBefore = new java.util.ArrayList<>();
            for (VanillaHudElement vanilla : HudManager.getVanillaElements()) {
                if (vanilla.isPlaced()) vanillaPlacedBefore.add(vanilla);
            }
            try {
                HudEditorFeature.INSTANCE.setEnabled(true);
                HudManager.refreshVisibleElements();
                if (HudManager.getActiveElements().stream().anyMatch(VanillaHudElement.class::isInstance)) {
                    throw new AssertionError("Unplaced vanilla HUD previews must not be drawn in the editor.");
                }
                for (VanillaHudElement vanilla : HudManager.getVanillaElements()) vanilla.setPlaced(true);
                HudManager.refreshVisibleElements();
                List<VanillaHudElement> vanillaElements = HudManager.getVanillaElements();
                if (vanillaElements.size() != VanillaHudElement.Part.values().length) {
                    throw new AssertionError("The vanilla HUD registry must contain each vanilla element exactly once.");
                }
                List<HudElement> activeInEditor = HudManager.getActiveElements();
                for (HudElement element : HudManager.getElements()) {
                    if (element instanceof VanillaHudElement && !activeInEditor.contains(element)) {
                        throw new AssertionError("Vanilla HUD editor previews must be included in the cached visible snapshot.");
                    }
                }
                try {
                    activeInEditor.clear();
                    throw new AssertionError("The cached visible HUD list must not be externally mutable.");
                } catch (UnsupportedOperationException expected) {
                    // The renderer receives a read-only view over the tick-refreshed active list.
                }

                HudEditorFeature.INSTANCE.setEnabled(false);
                HudManager.refreshVisibleElements();
                if (HudManager.getActiveElements().stream().anyMatch(VanillaHudElement.class::isInstance)) {
                    throw new AssertionError("Vanilla HUD editor previews must be absent when the editor is closed.");
                }
            } finally {
                for (VanillaHudElement vanilla : HudManager.getVanillaElements()) {
                    vanilla.setPlaced(vanillaPlacedBefore.contains(vanilla));
                }
                name.vantaclient.client.feature.VanillaHudFeature.INSTANCE.setEnabled(originalVanillaFeature);
                HudEditorFeature.INSTANCE.setEnabled(originalEditorEnabled);
                HudManager.refreshVisibleElements();
            }
        });
    }

    private static void verifyHudHitboxGeometry(ClientGameTestContext context) {
        context.runOnClient(client -> {
            HudManager.init();
            name.vantaclient.client.hud.ArmorHudElement armor =
                    HudManager.getElements().stream()
                            .filter(name.vantaclient.client.hud.ArmorHudElement.class::isInstance)
                            .map(name.vantaclient.client.hud.ArmorHudElement.class::cast)
                            .findFirst()
                            .orElseThrow(() -> new AssertionError("Armor HUD is missing from the registry."));

            boolean originalOrientation = armor.isHorizontal();
            try {
                armor.setHorizontal(true);
                float guiScaleCompensation = name.vantaclient.client.hudeditor.HudElement
                        .guiScaleCompensation(client.getWindow().getGuiScale());
                int expectedTopExpansion = Math.round(10 * armor.getScale() * guiScaleCompensation);
                if (armor.getHeight() != 20
                        || armor.getHitboxY() != armor.getY() - expectedTopExpansion
                        || armor.getHitboxHeight() != armor.getScaledHeight() + expectedTopExpansion
                        || armor.getWidth() < 82) {
                    throw new AssertionError("Horizontal armor HUD hitbox must fit its actual label and bar area.");
                }
                if (!armor.isHovered(armor.getX() + 4, armor.getY() - Math.max(1, expectedTopExpansion / 2))) {
                    throw new AssertionError("The horizontal armor label area must be part of its draggable hitbox.");
                }

                armor.setHorizontal(false);
                if (armor.getHeight() != 86
                        || armor.getHitboxHeight() != armor.getScaledHeight()
                        || armor.getWidth() < 16) {
                    throw new AssertionError("Vertical armor HUD hitbox must fit its four rendered slots and labels.");
                }
            } finally {
                armor.setHorizontal(originalOrientation);
            }
        });
    }

    /** Logs coarse colour statistics so CI output shows whether the lobby world is actually visible. */
    private static void logTitlePixels(Path screenshot, String label) {
        try {
            java.awt.image.BufferedImage image = javax.imageio.ImageIO.read(screenshot.toFile());
            if (image == null) return;
            StringBuilder out = new StringBuilder("VANTA_PIXELS " + label + " " + image.getWidth() + "x" + image.getHeight());
            for (int gy = 0; gy < 3; gy++) {
                for (int gx = 0; gx < 3; gx++) {
                    int x0 = image.getWidth() * gx / 3, x1 = image.getWidth() * (gx + 1) / 3;
                    int y0 = image.getHeight() * gy / 3, y1 = image.getHeight() * (gy + 1) / 3;
                    long r = 0, g = 0, b = 0, n = 0;
                    for (int y = y0; y < y1; y += 4) {
                        for (int x = x0; x < x1; x += 4) {
                            int rgb = image.getRGB(x, y);
                            r += (rgb >> 16) & 255; g += (rgb >> 8) & 255; b += rgb & 255; n++;
                        }
                    }
                    out.append(" [").append(gx).append(gy).append(":").append(r / n).append(",")
                            .append(g / n).append(",").append(b / n).append("]");
                }
            }
            System.out.println(out);
        } catch (java.io.IOException exception) {
            System.out.println("VANTA_PIXELS failed " + exception);
        }
    }

    private static void captureTitleScreen(ClientGameTestContext context,
                                            VantaSettingsScreen settingsScreen,
                                            String viewportLabel, int... tourSteps) {
        TitleScreen titleScreen = context.computeOnClient(client -> new TitleScreen());
        context.setScreen(() -> titleScreen);
        context.waitForScreen(TitleScreen.class);
        // Wait for the first real terrain frame instead of sleeping a fixed four seconds.
        // This captures the camera near the beginning of its entrance, not after it has settled.
        boolean worldReady = false;
        for (int tick = 0; tick < 200 && !worldReady; tick++) {
            context.waitTicks(1);
            worldReady = context.computeOnClient(client -> VantaLobbyWorld.isWorldReadyForDisplay());
        }
        if (!worldReady) {
            throw new AssertionError("Title lobby did not finish compiling its terrain within 200 ticks.");
        }

        // Capture the authored resting composition, not the first partial chunk frame or
        // the wide, elevated opening pose. The runtime still plays the five-second entrance.
        for (int tick = 0; tick < 110; tick++) {
            if (context.computeOnClient(client -> VantaLobbyScene.cameraElapsedMillis() >= 5_000L)) break;
            context.waitTicks(1);
        }
        if (context.computeOnClient(client -> VantaLobbyScene.cameraElapsedMillis() < 5_000L)) {
            throw new AssertionError("Lobby camera entrance did not reach its settled composition.");
        }
        if (!context.computeOnClient(client -> LobbyGradeRenderer.isLoaded()
                && !LobbyGradeRenderer.hasFailed())) {
            throw new AssertionError("Lobby cinematic post-processing did not load and render successfully.");
        }
        context.runOnClient(client -> {
            if (!VantaLobbyWorld.isWorldReadyForDisplay()) {
                throw new AssertionError("Title lobby lost its rendered world before the screenshot.");
            }
            // The Vanta title style paints its own labels over unlabeled widgets, so assert on
            // the widget set instead: vanilla navigation plus the top-right actions, footer
            // links and popup controls must all have been added.
            long widgets = titleScreen.children().stream()
                    .filter(net.minecraft.client.gui.components.AbstractWidget.class::isInstance)
                    .count();
            if (widgets < 16) {
                throw new AssertionError("Title screen is missing its Vanta controls (" + widgets + " widgets).");
            }
        });

        if (tourSteps.length > 0) {
            for (int step : tourSteps) {
                context.runOnClient(client -> name.vantaclient.client.gui.title.VantaTitleUi.showTourStep(step));
                context.waitTicks(40);
                Path tourShot = context.takeScreenshot("vanta-tour-step" + step + "-" + viewportLabel);
                if (!Files.isRegularFile(tourShot)) {
                    throw new AssertionError("Minecraft did not produce tour screenshot: " + tourShot);
                }
            }
            context.setScreen(() -> settingsScreen);
            context.waitForScreen(VantaSettingsScreen.class);
            return;
        }
        Path screenshot = context.takeScreenshot("vanta-menu-" + viewportLabel);
        if (!Files.isRegularFile(screenshot)) {
            throw new AssertionError("Minecraft did not produce title menu screenshot: " + screenshot);
        }
        logTitlePixels(screenshot, viewportLabel);
        try {
            if (Files.size(screenshot) < 1_024L) {
                throw new AssertionError("Title menu screenshot is unexpectedly small: " + screenshot);
            }
        } catch (java.io.IOException exception) {
            throw new AssertionError("Could not verify title menu screenshot: " + screenshot, exception);
        }

        context.setScreen(() -> settingsScreen);
        context.waitForScreen(VantaSettingsScreen.class);
    }

    private static void captureHudEditor(ClientGameTestContext context,
                                         VantaSettingsScreen settingsScreen,
                                         String viewportLabel) {
        HudEditorScreen editor = context.computeOnClient(client -> new HudEditorScreen(null));
        context.setScreen(() -> editor);
        context.waitForScreen(HudEditorScreen.class);
        HudElement[] previewElements = new HudElement[2];
        int[] originalPositions = new int[4];
        boolean[] originalBackgrounds = new boolean[2];
        boolean[] originalConnect = new boolean[1];
        int[] originalConnectionGap = new int[1];
        boolean[] originalSnapToGrid = new boolean[1];
        boolean[] originalPlaced = new boolean[2];
        List<HudElement> otherPlaced = new java.util.ArrayList<>();
        context.runOnClient(client -> {
            HudManager.init();
            HudElement keystrokes = HudManager.getElements().stream()
                    .filter(element -> element.getBackgroundId().equals("KeystrokesHudElement"))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Keystrokes HUD is missing from the editor registry."));
            HudElement fps = HudManager.getElements().stream()
                    .filter(element -> element.getBackgroundId().equals("FpsHudElement"))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("FPS HUD is missing from the editor registry."));
            originalPlaced[0] = keystrokes.isPlaced();
            originalPlaced[1] = fps.isPlaced();
            HudManager.remove(keystrokes);
            HudManager.remove(fps);
            for (HudElement element : HudManager.getElements()) {
                if (!element.isPlaced()) continue;
                otherPlaced.add(element);
                element.setPlaced(false);
            }
            HudManager.refreshVisibleElements();
            if (!HudManager.getActiveElements().isEmpty()) {
                throw new AssertionError("The HUD editor must not draw any HUD before one is placed.");
            }

            previewElements[0] = keystrokes;
            previewElements[1] = fps;
            originalPositions[0] = keystrokes.getX();
            originalPositions[1] = keystrokes.getY();
            originalPositions[2] = fps.getX();
            originalPositions[3] = fps.getY();

            VantaClientPreferences preferences = VantaClientPreferences.get();
            originalBackgrounds[0] = preferences.isHudBackgroundEnabled(keystrokes.getBackgroundId());
            originalBackgrounds[1] = preferences.isHudBackgroundEnabled(fps.getBackgroundId());
            originalConnect[0] = preferences.connectHudBackgrounds;
            originalConnectionGap[0] = preferences.hudBackgroundConnectionGap;
            originalSnapToGrid[0] = preferences.hudSnapToGrid;

            preferences.hudSnapToGrid = false;
            preferences.connectHudBackgrounds = true;
            preferences.hudBackgroundConnectionGap = 4;
            keystrokes.move(330, 110);
            fps.move(keystrokes.getX() + keystrokes.getHitboxWidth() + 2, keystrokes.getY());
            preferences.setHudBackgroundEnabled(keystrokes.getBackgroundId(), true);
            preferences.setHudBackgroundEnabled(fps.getBackgroundId(), true);

            var connected = HudBackgroundRenderer.mergeConnectedBounds(List.of(
                    new HudBackgroundRenderer.Bounds(
                            keystrokes.getHitboxX(), keystrokes.getHitboxY(),
                            keystrokes.getHitboxX() + keystrokes.getHitboxWidth(),
                            keystrokes.getHitboxY() + keystrokes.getHitboxHeight()),
                    new HudBackgroundRenderer.Bounds(
                            fps.getHitboxX(), fps.getHitboxY(),
                            fps.getHitboxX() + fps.getHitboxWidth(),
                            fps.getHitboxY() + fps.getHitboxHeight())
            ), preferences.hudBackgroundConnectionGap);
            if (connected.size() != 1) {
                throw new AssertionError("Adjacent HUD elements should share one connected background: "
                        + connected);
            }
        });
        context.waitTicks(2);
        Path emptyEditor = context.takeScreenshot("vanta-hud-editor-empty-" + viewportLabel);
        if (!Files.isRegularFile(emptyEditor)) {
            throw new AssertionError("Minecraft did not produce empty HUD editor screenshot: " + emptyEditor);
        }
        context.runOnClient(client -> {
            HudManager.place(previewElements[0], 330, 110);
            HudManager.place(previewElements[1], previewElements[0].getX()
                    + previewElements[0].getHitboxWidth() + 2, previewElements[0].getY());
            HudSettingsPanel.setSelected(previewElements[0]);
        });
        context.waitTicks(2);

        try {
            Path screenshot = context.takeScreenshot("vanta-hud-editor-" + viewportLabel);
            if (!Files.isRegularFile(screenshot)) {
                throw new AssertionError("Minecraft did not produce HUD editor screenshot: " + screenshot);
            }
            try {
                if (Files.size(screenshot) < 1_024L) {
                    throw new AssertionError("HUD editor screenshot is unexpectedly small: " + screenshot);
                }
            } catch (java.io.IOException exception) {
                throw new AssertionError("Could not verify HUD editor screenshot: " + screenshot, exception);
            }
            if (viewportLabel.equals("1280x720-gui1")) {
                context.runOnClient(client -> {
                    VantaClientPreferences preferences = VantaClientPreferences.get();
                    VantaClientPreferences.HudStyle fpsStyle =
                            preferences.editHudStyle(previewElements[1].getBackgroundId());
                    fpsStyle.textColor = 0xFF5FE0E6;
                    fpsStyle.hideLabel = true;
                    fpsStyle.backgroundColor = 0xCC32183A;
                    preferences.editHudStyle(previewElements[0].getBackgroundId()).rainbow = true;
                    HudElement.advanceLayoutRevision();
                });
                context.waitTicks(3);
                context.takeScreenshot("vanta-hud-editor-styled-" + viewportLabel);
                context.runOnClient(client -> {
                    VantaClientPreferences.get().hudStyles.clear();
                    HudElement.advanceLayoutRevision();
                });
                context.runOnClient(client -> editor.setLibraryCollapsed(true));
                context.waitTicks(10);
                Path collapsedShot = context.takeScreenshot("vanta-hud-editor-library-collapsed-" + viewportLabel);
                if (!Files.isRegularFile(collapsedShot)) {
                    throw new AssertionError("Minecraft did not produce collapsed library screenshot: " + collapsedShot);
                }
                context.runOnClient(client -> editor.setLibraryCollapsed(false));
            }
        } finally {
            context.runOnClient(client -> {
                VantaClientPreferences preferences = VantaClientPreferences.get();
                for (int i = 0; i < previewElements.length; i++) {
                    HudElement element = previewElements[i];
                    if (element == null) continue;
                    element.move(originalPositions[i * 2], originalPositions[i * 2 + 1]);
                    element.setPlaced(originalPlaced[i]);
                    preferences.setHudBackgroundEnabled(
                            element.getBackgroundId(), originalBackgrounds[i]);
                }
                for (HudElement element : otherPlaced) element.setPlaced(true);
                preferences.connectHudBackgrounds = originalConnect[0];
                preferences.hudBackgroundConnectionGap = originalConnectionGap[0];
                preferences.hudSnapToGrid = originalSnapToGrid[0];
                VantaClientPreferences.save();
                HudManager.refreshVisibleElements();
            });
        }

        context.setScreen(() -> settingsScreen);
        context.waitForScreen(VantaSettingsScreen.class);
    }

    private static void captureModrinthBrowser(ClientGameTestContext context,
                                                VantaSettingsScreen settingsScreen,
                                                String viewportLabel) {
        List<ModrinthBrowserService.Project> previewProjects = java.util.List.of(
                new ModrinthBrowserService.Project("fabric-api", "Fabric API",
                        "Core hooks and compatibility layer used by Fabric mods.",
                        "Fabric", "", 22_000_000),
                new ModrinthBrowserService.Project("sodium", "Sodium",
                        "Rendering optimisation for smoother frame pacing and higher performance.",
                        "CaffeineMC", "", 18_000_000),
                new ModrinthBrowserService.Project("lithium", "Lithium",
                        "General-purpose game logic optimisation.",
                        "CaffeineMC", "", 8_000_000),
                new ModrinthBrowserService.Project("modmenu", "Mod Menu",
                        "Browse installed mods and open the configuration screens they provide.",
                        "Prospector", "", 35_000_000),
                new ModrinthBrowserService.Project("indium", "Indium",
                        "Rendering API compatibility for mods using Fabric rendering hooks.",
                        "comp500", "", 4_000_000),
                new ModrinthBrowserService.Project("entityculling", "Entity Culling",
                        "Skip rendering entities and block entities that are not visible.",
                        "tr7zw", "", 6_000_000)
        );
        VantaModrinthBrowserScreen browser = context.computeOnClient(
                client -> new VantaModrinthBrowserScreen(settingsScreen, previewProjects));
        context.setScreen(() -> browser);
        context.waitForScreen(VantaModrinthBrowserScreen.class);
        context.waitTicks(3);

        Path screenshot = context.takeScreenshot("vanta-modrinth-" + viewportLabel);
        if (!Files.isRegularFile(screenshot)) {
            throw new AssertionError("Minecraft did not produce Modrinth browser screenshot: " + screenshot);
        }
        try {
            if (Files.size(screenshot) < 1_024L) {
                throw new AssertionError("Modrinth screenshot is unexpectedly small: " + screenshot);
            }
        } catch (java.io.IOException exception) {
            throw new AssertionError("Could not verify Modrinth screenshot: " + screenshot, exception);
        }

        VantaModrinthBrowserScreen progressBrowser = context.computeOnClient(
                client -> new VantaModrinthBrowserScreen(settingsScreen, previewProjects, true));
        context.setScreen(() -> progressBrowser);
        context.waitForScreen(VantaModrinthBrowserScreen.class);
        context.waitTicks(3);
        Path progressScreenshot = context.takeScreenshot("vanta-modrinth-progress-" + viewportLabel);
        if (!Files.isRegularFile(progressScreenshot)) {
            throw new AssertionError("Minecraft did not produce Modrinth progress screenshot: "
                    + progressScreenshot);
        }
        try {
            if (Files.size(progressScreenshot) < 1_024L) {
                throw new AssertionError("Modrinth progress screenshot is unexpectedly small: "
                        + progressScreenshot);
            }
        } catch (java.io.IOException exception) {
            throw new AssertionError("Could not verify Modrinth progress screenshot: "
                    + progressScreenshot, exception);
        }

        context.setScreen(() -> settingsScreen);
        context.waitForScreen(VantaSettingsScreen.class);
    }

    /** Draws the same screen through NanoVG (OpenGL) and through the Blaze3D renderer used on Vulkan. */
    private static void captureBlazeParity(ClientGameTestContext context, VantaSettingsScreen settingsScreen) {
        for (boolean blaze : new boolean[]{false, true}) {
            context.runOnClient(client -> name.vantaclient.client.gui.nvg.NanoVgContext.setForceBlaze(blaze));
            context.setScreen(() -> settingsScreen);
            context.waitForScreen(VantaSettingsScreen.class);
            context.waitTicks(5);
            Path shot = context.takeScreenshot("vanta-parity-" + (blaze ? "blaze" : "nanovg") + "-1920x1080-gui3");
            if (!Files.isRegularFile(shot)) {
                throw new AssertionError("Minecraft did not produce parity screenshot: " + shot);
            }
        }
        context.runOnClient(client -> name.vantaclient.client.gui.nvg.NanoVgContext.setForceBlaze(false));
    }

    private static void captureNanoVgSpike(ClientGameTestContext context) {
        context.setScreen(() -> new name.vantaclient.client.gui.nvg.NanoVgSpikeScreen());
        context.waitForScreen(name.vantaclient.client.gui.nvg.NanoVgSpikeScreen.class);
        context.waitTicks(3);
        Path screenshot = context.takeScreenshot("vanta-nanovg-spike-1920x1080");
        if (!Files.isRegularFile(screenshot)) {
            throw new AssertionError("Minecraft did not produce NanoVG screenshot: " + screenshot);
        }
    }

    private static void captureIntegrationsLibrary(ClientGameTestContext context,
                                                     VantaSettingsScreen settingsScreen,
                                                     String viewportLabel) {
        List<ExperimentalModHotLoader.AvailableMod> previewMods = List.of(
                new ExperimentalModHotLoader.AvailableMod("fabric-api", "Fabric API",
                        "0.141.4+1.21.11", java.nio.file.Path.of("fabric-api.jar"), ""),
                new ExperimentalModHotLoader.AvailableMod("sodium", "Sodium",
                        "0.8.4", java.nio.file.Path.of("sodium.jar"), ""),
                new ExperimentalModHotLoader.AvailableMod("lithium", "Lithium",
                        "0.20.0", java.nio.file.Path.of("lithium.jar"), ""),
                new ExperimentalModHotLoader.AvailableMod("modmenu", "Mod Menu",
                        "16.0.0", java.nio.file.Path.of("modmenu.jar"), ""),
                new ExperimentalModHotLoader.AvailableMod("indium", "Indium",
                        "1.0.36", java.nio.file.Path.of("indium.jar"), ""),
                new ExperimentalModHotLoader.AvailableMod("entityculling", "Entity Culling",
                        "1.8.0", java.nio.file.Path.of("entityculling.jar"), "")
        );
        VantaIntegrationsScreen library = context.computeOnClient(
                client -> new VantaIntegrationsScreen(settingsScreen, previewMods));
        context.setScreen(() -> library);
        context.waitForScreen(VantaIntegrationsScreen.class);
        context.waitTicks(3);

        Path screenshot = context.takeScreenshot("vanta-integrations-" + viewportLabel);
        if (!Files.isRegularFile(screenshot)) {
            throw new AssertionError("Minecraft did not produce integrations screenshot: " + screenshot);
        }
        try {
            if (Files.size(screenshot) < 1_024L) {
                throw new AssertionError("Integrations screenshot is unexpectedly small: " + screenshot);
            }
        } catch (java.io.IOException exception) {
            throw new AssertionError("Could not verify integrations screenshot: " + screenshot, exception);
        }

        VantaIntegrationsScreen details = context.computeOnClient(
                client -> new VantaIntegrationsScreen(settingsScreen, previewMods, "sodium"));
        context.setScreen(() -> details);
        context.waitForScreen(VantaIntegrationsScreen.class);
        context.waitTicks(3);

        Path detailsScreenshot = context.takeScreenshot("vanta-integration-details-" + viewportLabel);
        if (!Files.isRegularFile(detailsScreenshot)) {
            throw new AssertionError("Minecraft did not produce integration details screenshot: "
                    + detailsScreenshot);
        }
        try {
            if (Files.size(detailsScreenshot) < 1_024L) {
                throw new AssertionError("Integration details screenshot is unexpectedly small: "
                        + detailsScreenshot);
            }
        } catch (java.io.IOException exception) {
            throw new AssertionError("Could not verify integration details screenshot: "
                    + detailsScreenshot, exception);
        }

        context.setScreen(() -> settingsScreen);
        context.waitForScreen(VantaSettingsScreen.class);
    }

    /**
     * Captures the real Vanta integration settings screen using the Bondies Utils EZ
     * descriptor contract. The private Bondies repository is intentionally not checked
     * out by CI; this deterministic fixture mirrors its committed integration descriptor.
     */
    private static void captureBondiesIntegrationSettings(ClientGameTestContext context,
                                                            VantaSettingsScreen settingsScreen,
                                                            String viewportLabel) {
        name.vantaclient.api.ModDescriptor descriptor = context.computeOnClient(client ->
                createBondiesUtilsPreviewDescriptor());
        name.vantaclient.api.VantaClientApi.registerMod(descriptor);

        context.setScreen(() -> settingsScreen);
        context.waitForScreen(VantaSettingsScreen.class);
        context.runOnClient(client -> settingsScreen.navigate(
                name.vantaclient.client.gui.menu.MenuHost.Route.of(
                        name.vantaclient.client.gui.menu.MenuHost.Page.INTEGRATIONS)));
        context.waitTicks(3);
        captureIntegrationScreenshot(context,
                "vanta-integrations-main-ui-" + viewportLabel);

        context.runOnClient(client -> settingsScreen.navigate(new
                name.vantaclient.client.gui.menu.MenuHost.Route(
                        name.vantaclient.client.gui.menu.MenuHost.Page.INTEGRATION,
                        "bondies-utills-ez")));
        context.waitTicks(3);
        captureIntegrationScreenshot(context,
                "vanta-integration-bondies-utils-ez-main-ui-" + viewportLabel);
        context.setScreen(() -> settingsScreen);
        context.waitForScreen(VantaSettingsScreen.class);
    }

    private static void captureBondiesHudEditor(ClientGameTestContext context,
                                                   VantaSettingsScreen settingsScreen,
                                                   String viewportLabel) {
        BondiesPreviewHud preview = context.computeOnClient(client -> new BondiesPreviewHud(
                "fps", "Bondies FPS", "FPS: " + client.getFps()));
        List<BondiesPreviewHud> previews = List.of(
                preview,
                new BondiesPreviewHud("coordinates", "Bondies Coordinates", "XYZ: 0.0 / 64.0 / 0.0 NORTH"),
                new BondiesPreviewHud("ping", "Bondies Ping", "Ping: 32 ms"),
                new BondiesPreviewHud("keystrokes", "Bondies Keystrokes", "W   A S D"),
                new BondiesPreviewHud("armor", "Bondies Armor", "H: 100%  C: 100%  L: 100%  B: 100%")
        );
        context.runOnClient(client -> previews.forEach(element ->
                name.vantaclient.api.VantaClientApi.registerHud("bondies-utills-ez", element)));
        context.runOnClient(client -> {
            List<HudElement> elements = HudManager.getElements();
            for (String label : List.of("Bondies FPS", "Bondies Coordinates",
                    "Bondies Ping", "Bondies Keystrokes", "Bondies Armor")) {
                if (elements.stream().noneMatch(element -> element.getDisplayName().equals(label))) {
                    throw new AssertionError("Vanta HUD editor did not discover " + label);
                }
            }
            HudElement registered = elements.stream()
                    .filter(element -> element.getDisplayName().equals("Bondies FPS"))
                    .findFirst().orElseThrow();
            registered.move(72, 54);
            registered.savePosition();
            registered.setScale(1.25f);
            if (preview.x <= 0.0f || preview.y <= 0.0f
                    || Math.abs(preview.scale - 1.25f) > 0.001f) {
                throw new AssertionError("Vanta HUD editor did not persist position/scale callbacks");
            }
            HudManager.refreshVisibleElements();
        });

        HudEditorScreen editor = context.computeOnClient(client -> new HudEditorScreen(settingsScreen));
        context.setScreen(() -> editor);
        context.waitForScreen(HudEditorScreen.class);
        context.waitTicks(3);
        captureIntegrationScreenshot(context,
                "vanta-bondies-fps-hud-editor-" + viewportLabel);

        context.runOnClient(client -> {
            name.vantaclient.api.VantaClientApi.unregisterHuds("bondies-utills-ez");
            HudManager.refreshVisibleElements();
        });
        context.setScreen(() -> settingsScreen);
        context.waitForScreen(VantaSettingsScreen.class);
    }

    private static final class BondiesPreviewHud implements name.vantaclient.api.hud.VantaHudElement {
        private final String id;
        private final String name;
        private final String text;
        private float x = 0.05f;
        private float y = 0.05f;
        private float scale = 1.0f;

        private BondiesPreviewHud(String id, String name, String text) {
            this.id = id;
            this.name = name;
            this.text = text;
            this.x = 0.02f;
            this.y = switch (id) {
                case "fps" -> 0.02f;
                case "coordinates" -> 0.10f;
                case "ping" -> 0.17f;
                case "keystrokes" -> 0.24f;
                case "armor" -> 0.35f;
                default -> 0.05f;
            };
        }

        @Override public String id() { return id; }
        @Override public String displayName() { return name; }
        @Override public int getWidth() { return Minecraft.getInstance().font.width(text); }
        @Override public int getHeight() { return Minecraft.getInstance().font.lineHeight; }
        @Override public void render(GuiGraphics graphics) {
            graphics.drawString(Minecraft.getInstance().font, text, 0, 0, 0xFFFFFFFF);
        }
        @Override public float initialX() { return x; }
        @Override public float initialY() { return y; }
        @Override public float initialScale() { return scale; }
        @Override public void onPositionChanged(float x, float y) { this.x = x; this.y = y; }
        @Override public void onScaleChanged(float scale) { this.scale = scale; }
    }

    private static void captureIntegrationScreenshot(ClientGameTestContext context, String name) {
        Path screenshot = context.takeScreenshot(name);
        if (!Files.isRegularFile(screenshot)) {
            throw new AssertionError("Minecraft did not produce integration screenshot: " + screenshot);
        }
        try {
            if (Files.size(screenshot) < 1_024L) {
                throw new AssertionError("Integration screenshot is unexpectedly small: " + screenshot);
            }
        } catch (java.io.IOException exception) {
            throw new AssertionError("Could not verify integration screenshot: " + screenshot, exception);
        }
        System.out.println("[Vanta UI] Captured main-menu integration page " + name + " -> " + screenshot);
    }

    /**
     * Mirrors BondiesVantaIntegration#createDescriptor from Bondies Utils EZ.
     * Values are inert preview state; the screenshot exercises Vanta's production UI.
     */
    private static name.vantaclient.api.ModDescriptor createBondiesUtilsPreviewDescriptor() {
        return name.vantaclient.api.ModDescriptor.builder("bondies-utills-ez", "Bondies Utils EZ")
                .description("Configure Bondies HUD overlays and player tier nametags from Vanta Client.")
                .version("1")
                .setting(name.vantaclient.api.setting.SettingDefinition.bool(
                        "fps.enabled", "FPS HUD", "Show or hide the FPS counter.",
                        true, () -> true, value -> {}))
                .setting(name.vantaclient.api.setting.SettingDefinition.integer(
                        "fps.font-size", "FPS font size", "Text size in pixels.",
                        16, 4, 64, () -> 16, value -> {}))
                .setting(name.vantaclient.api.setting.SettingDefinition.string(
                        "fps.color", "FPS color", "Six-digit RGB hex color, for example #FFFFFF.",
                        "#FFFFFF", 7, () -> "#FFFFFF", value -> {}))
                .setting(name.vantaclient.api.setting.SettingDefinition.bool(
                        "coordinates.enabled", "Coordinates HUD",
                        "Show your XYZ position and horizontal facing direction.",
                        false, () -> false, value -> {}))
                .setting(name.vantaclient.api.setting.SettingDefinition.bool(
                        "ping.enabled", "Ping HUD", "Show your current server latency.",
                        false, () -> false, value -> {}))
                .setting(name.vantaclient.api.setting.SettingDefinition.bool(
                        "keystrokes.enabled", "Keystrokes HUD",
                        "Show a compact WASD and jump-key display.",
                        false, () -> false, value -> {}))
                .setting(name.vantaclient.api.setting.SettingDefinition.bool(
                        "armor.enabled", "Armor HUD",
                        "Show remaining durability for helmet, chestplate, leggings, and boots.",
                        false, () -> false, value -> {}))
                .setting(name.vantaclient.api.setting.SettingDefinition.enumeration(
                        "fps.format", "FPS format", "Choose how the FPS value is displayed.",
                        BondiesFpsFormat.class, BondiesFpsFormat.LABEL_PREFIX,
                        () -> BondiesFpsFormat.LABEL_PREFIX, value -> {}))
                .setting(name.vantaclient.api.setting.SettingDefinition.bool(
                        "tier.enabled", "TierTagger", "Show player tiers beside player nametags.",
                        true, () -> true, value -> {}))
                .setting(name.vantaclient.api.setting.SettingDefinition.enumeration(
                        "tier.provider", "Tier provider",
                        "Select the service used to look up player tiers.",
                        BondiesTierProvider.class, BondiesTierProvider.MCTIERS,
                        () -> BondiesTierProvider.MCTIERS, value -> {}))
                .setting(name.vantaclient.api.setting.SettingDefinition.string(
                        "tier.mode", "Tier mode",
                        "Mode ID for the selected provider (for example sword, axe, pot, uhc or overall).",
                        "sword", 32, () -> "sword", value -> {}))
                .setting(name.vantaclient.api.setting.SettingDefinition.enumeration(
                        "tier.position", "Tier position",
                        "Where the tier label appears relative to the nametag.",
                        BondiesTierPosition.class, BondiesTierPosition.SIDE,
                        () -> BondiesTierPosition.SIDE, value -> {}))
                .build();
    }

    private enum BondiesFpsFormat { LABEL_PREFIX, VALUE_SUFFIX, VALUE_ONLY }
    private enum BondiesTierProvider { MCTIERS, PVPHQ, MCPVP }
    private enum BondiesTierPosition { SIDE, ABOVE, BELOW }

    private static void captureWorldShareScreen(ClientGameTestContext context,
                                                 VantaSettingsScreen settingsScreen,
                                                 String viewportLabel) {
        VantaWorldShareScreen shareScreen = context.computeOnClient(
                client -> new VantaWorldShareScreen(settingsScreen));
        context.setScreen(() -> shareScreen);
        context.waitForScreen(VantaWorldShareScreen.class);
        context.waitTicks(3);

        Path screenshot = context.takeScreenshot("vanta-world-share-" + viewportLabel);
        if (!Files.isRegularFile(screenshot)) {
            throw new AssertionError("Minecraft did not produce world-sharing screenshot: " + screenshot);
        }
        try {
            if (Files.size(screenshot) < 1_024L) {
                throw new AssertionError("World-sharing screenshot is unexpectedly small: " + screenshot);
            }
        } catch (java.io.IOException exception) {
            throw new AssertionError("Could not verify world-sharing screenshot: " + screenshot, exception);
        }

        context.setScreen(() -> settingsScreen);
        context.waitForScreen(VantaSettingsScreen.class);
    }

    private static void captureReplacementScreen(ClientGameTestContext context, String name, boolean addPanel) {
        VantaServersScreen screen = context.computeOnClient(
                client -> new VantaServersScreen(client.screen));
        context.setScreen(() -> screen);
        context.waitForScreen(VantaServersScreen.class);
        if (addPanel) context.runOnClient(client -> screen.showAddPanelForTest());
        context.waitTicks(12);
        assertScreenshot(context.takeScreenshot(name));
    }

    private static void captureWorldsScreen(ClientGameTestContext context, String name) {
        VantaWorldsScreen screen = context.computeOnClient(
                client -> new VantaWorldsScreen(client.screen));
        context.setScreen(() -> screen);
        context.waitForScreen(VantaWorldsScreen.class);
        context.waitTicks(20);
        assertScreenshot(context.takeScreenshot(name));
    }

    private static void captureSettingsScreen(ClientGameTestContext context, String kind) {
        net.minecraft.client.gui.screens.Screen screen = context.computeOnClient(client ->
                kind.equals("stats") ? new VantaStatsScreen(client.screen) : VantaSettingsPages.create(kind, client.screen));
        if (screen == null) throw new AssertionError("No Vanta page for " + kind);
        context.setScreen(() -> screen);
        context.waitTicks(20);
        assertScreenshot(context.takeScreenshot("vanta-" + kind + "-1280x720-gui1"));
    }

    private static void assertScreenshot(Path screenshot) {
        try {
            if (!Files.isRegularFile(screenshot) || Files.size(screenshot) < 1_024L) {
                throw new AssertionError("Screenshot missing or unexpectedly small: " + screenshot);
            }
        } catch (java.io.IOException exception) {
            throw new AssertionError("Could not verify screenshot: " + screenshot, exception);
        }
    }

    private static void configureViewport(ClientGameTestContext context,
                                          int width, int height, int guiScale) {
        context.runOnClient(client -> {
            client.getWindow().setWindowed(width, height);
            client.options.guiScale().set(guiScale);
        });
        context.waitTicks(3);
    }

    private static void capturePages(ClientGameTestContext context,
                                     VantaSettingsScreen screen,
                                     String viewportLabel) {
        capturePage(context, screen, PAGE_MODS_GRID, "vanta-ui-" + viewportLabel + "-mods");
        capturePage(context, screen, PAGE_MODS_LIST, "vanta-ui-" + viewportLabel + "-mods-list");
        capturePage(context, screen, PAGE_PROFILES, "vanta-ui-" + viewportLabel + "-profiles");
        capturePage(context, screen, PAGE_KEYBINDS, "vanta-ui-" + viewportLabel + "-keybinds");
        capturePage(context, screen, PAGE_THEMES, "vanta-ui-" + viewportLabel + "-themes");
        capturePage(context, screen, PAGE_PREFERENCES, "vanta-ui-" + viewportLabel + "-preferences");
        capturePage(context, screen, PAGE_MOD_SETTINGS, "vanta-ui-" + viewportLabel + "-mod-settings");
        capturePage(context, screen, PAGE_MODS_FILTERED, "vanta-ui-" + viewportLabel + "-mods-hud");
    }

    private static void capturePage(ClientGameTestContext context,
                                    VantaSettingsScreen screen,
                                    int page, String screenshotName) {
        context.runOnClient(client -> screen.setPageForScreenshot(page));
        context.waitTicks(2);

        Path screenshot = context.takeScreenshot(screenshotName);
        if (!Files.isRegularFile(screenshot)) {
            throw new AssertionError("Minecraft did not produce screenshot: " + screenshot);
        }

        try {
            if (Files.size(screenshot) < 1_024L) {
                throw new AssertionError("Screenshot is unexpectedly small: " + screenshot);
            }
        } catch (java.io.IOException exception) {
            throw new AssertionError("Could not verify screenshot: " + screenshot, exception);
        }

        System.out.println("[Vanta UI] Captured " + screenshotName + " -> " + screenshot);
    }
}
