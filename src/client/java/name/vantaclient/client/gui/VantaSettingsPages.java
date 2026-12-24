package name.vantaclient.client.gui;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.VantaSettingsPage.Section;
import name.vantaclient.client.gui.VantaSettingsPage.Tab;
import name.vantaclient.client.gui.VantaText.Weight;
import name.vantaclient.client.gui.framework.VantaUiTheme;
import name.vantaclient.client.gui.menu.MenuIcons;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.ChatOptionsScreen;
import net.minecraft.client.gui.screens.options.MouseSettingsScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.PlayerModelPart;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;

/** The Vanta replacements for vanilla's option subscreens, one layout each. */
public final class VantaSettingsPages {
    private VantaSettingsPages() {}

    /** The Vanta page for a vanilla options screen, or null if it is not one Vanta replaces. */
    public static Screen replacement(Screen vanilla, Screen parent) {
        if (!VantaClientPreferences.get().vantaOptionScreens) return null;
        Class<?> type = vanilla.getClass();
        if (type == SoundOptionsScreen.class) return build("sound", parent, vanilla);
        if (type == ChatOptionsScreen.class) return build("chat", parent, vanilla);
        if (type == AccessibilityOptionsScreen.class) return build("accessibility", parent, vanilla);
        if (type == MouseSettingsScreen.class) return build("mouse", parent, vanilla);
        if (type == SkinCustomizationScreen.class) return build("skin", parent, vanilla);
        // Sodium (and forks) replace the video screen themselves; their pages, nvidium's included, stay Sodium's.
        if (type == VideoSettingsScreen.class && !sodiumLike()) return build("video", parent, vanilla);
        return null;
    }

    /** Builds a page by name; used by the screenshot test. */
    public static Screen create(String kind, Screen parent) {
        Minecraft client = Minecraft.getInstance();
        Screen vanilla = switch (kind) {
            case "sound" -> new SoundOptionsScreen(parent, options());
            case "chat" -> new ChatOptionsScreen(parent, options());
            case "accessibility" -> new AccessibilityOptionsScreen(parent, options());
            case "mouse" -> new MouseSettingsScreen(parent, options());
            case "skin" -> new SkinCustomizationScreen(parent, options());
            default -> new VideoSettingsScreen(parent, client, options());
        };
        return build(kind, parent, vanilla);
    }

    private static Screen build(String kind, Screen parent, Screen vanilla) {
        SHOWN.clear();
        VantaSettingsPage page = switch (kind) {
            case "sound" -> sound(parent, vanilla);
            case "chat" -> chat(parent, vanilla);
            case "accessibility" -> accessibility(parent, vanilla);
            case "mouse" -> mouse(parent, vanilla);
            case "skin" -> skin(parent);
            default -> video(parent, vanilla);
        };
        page.replaces(vanilla);
        return page;
    }

    private static boolean sodiumLike() {
        FabricLoader loader = FabricLoader.getInstance();
        return loader.isModLoaded("sodium") || loader.isModLoaded("embeddium") || loader.isModLoaded("reeses-sodium-options");
    }

    private static Options options() {
        return Minecraft.getInstance().options;
    }

    /** Options the page being built has already placed. */
    private static final Set<OptionInstance<?>> SHOWN = Collections.newSetFromMap(new IdentityHashMap<>());

    private static Supplier<AbstractWidget> of(OptionInstance<?> option) {
        SHOWN.add(option);
        return () -> option.createButton(options(), 0, 0, 150);
    }

    private static Section section(String title, OptionInstance<?>... options) {
        List<Supplier<AbstractWidget>> list = new ArrayList<>();
        for (OptionInstance<?> option : options) list.add(of(option));
        return new Section(title, list);
    }

    /** Every option the game has, found by type so it holds on any Minecraft version. */
    private static List<OptionInstance<?>> allOptions() {
        List<OptionInstance<?>> all = new ArrayList<>();
        for (Method method : Options.class.getMethods()) {
            if (method.getParameterCount() != 0 || method.getReturnType() != OptionInstance.class) continue;
            try {
                all.add((OptionInstance<?>) method.invoke(options()));
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException(exception);
            }
        }
        for (SoundSource source : SoundSource.values()) all.add(options().getSoundSourceOptionInstance(source));
        return all;
    }

    /**
     * Whatever the vanilla screen offers that the page has not placed: options added by newer
     * versions or other mods, and vanilla's one-off widgets such as the fullscreen resolution.
     */
    private static List<Section> rest(Screen vanilla) {
        Minecraft client = Minecraft.getInstance();
        vanilla.init(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
        List<Supplier<AbstractWidget>> found = new ArrayList<>();
        List<OptionInstance<?>> all = allOptions();
        for (GuiEventListener child : vanilla.children()) {
            if (!(child instanceof OptionsList list)) continue;
            Set<AbstractWidget> known = Collections.newSetFromMap(new IdentityHashMap<>());
            for (OptionInstance<?> option : all) {
                AbstractWidget original = list.findOption(option);
                if (original == null) continue;
                known.add(original);
                if (SHOWN.contains(option)) continue;
                Supplier<AbstractWidget> fresh = of(option);
                found.add(() -> {
                    AbstractWidget widget = fresh.get();
                    widget.active = original.active;
                    return widget;
                });
            }
            for (GuiEventListener entry : ((ContainerEventHandler) list).children()) {
                if (!(entry instanceof ContainerEventHandler row)) continue;
                for (GuiEventListener inner : row.children()) {
                    if (inner instanceof AbstractWidget widget && !(inner instanceof StringWidget) && !known.contains(widget)) {
                        found.add(() -> widget);
                    }
                }
            }
        }
        return found.isEmpty() ? List.of() : List.of(new Section("More", found));
    }

    private static List<Section> with(List<Section> sections, Screen vanilla) {
        List<Section> all = new ArrayList<>(sections);
        all.addAll(rest(vanilla));
        return all;
    }

    private static String pretty(String name) {
        String lower = name.toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    // ------------------------------------------------------------------ sound: a mixer with level bars

    private static VantaSettingsPage sound(Screen parent, Screen vanilla) {
        Options o = options();
        List<Supplier<AbstractWidget>> channels = new ArrayList<>();
        for (SoundSource source : SoundSource.values()) {
            if (source == SoundSource.MASTER) continue;
            channels.add(of(o.getSoundSourceOptionInstance(source)));
        }
        List<Section> sections = List.of(
                new Section("Master", List.of(of(o.getSoundSourceOptionInstance(SoundSource.MASTER)))),
                new Section("Channels", channels),
                section("Extras", o.soundDevice(), o.showSubtitles(), o.directionalAudio(), o.musicFrequency(), o.musicToast()));
        return new VantaSettingsPage(parent, "Sound", "Mix every channel", MenuIcons.Icon.BELL, 0xFF7C9CFF,
                List.of(new Tab("", with(sections, vanilla))), 190, false, 2) {
            @Override
            protected void drawSide(GuiGraphicsExtractor g, int x, int y, int w, int h, float a) {
                VantaText.draw(g, "Mix", x, y + 4, 12, VantaText.withAlpha(tint, a), Weight.BOLD);
                SoundSource[] all = SoundSource.values();
                int rowH = Math.min(26, (h - 24) / all.length);
                for (int i = 0; i < all.length; i++) {
                    int ry = y + 22 + i * rowH;
                    double level = options().getSoundSourceOptionInstance(all[i]).get();
                    VantaText.draw(g, pretty(all[i].name()), x, ry + 6, 10, VantaText.withAlpha(0xFFA3AFC3, a), Weight.REGULAR);
                    int barX = x + 64;
                    int barW = w - 64;
                    VantaUiTheme.fillSquircle(g, barX, ry + 1, barW, 10, 5, VantaText.withAlpha(0xFF232426, a));
                    int fill = Math.max(10, (int) Math.round(barW * level));
                    VantaUiTheme.fillSquircle(g, barX, ry + 1, Math.min(barW, fill), 10, 5, VantaText.withAlpha(tint, 0.85f * a));
                }
            }
        };
    }

    // ------------------------------------------------------------------ chat: live preview

    private static VantaSettingsPage chat(Screen parent, Screen vanilla) {
        Options o = options();
        List<Section> sections = List.of(
                section("Display", o.chatVisibility(), o.chatColors(), o.chatLinks(), o.chatLinksPrompt(), o.onlyShowSecureChat()),
                section("Appearance", o.chatOpacity(), o.textBackgroundOpacity(), o.chatScale(), o.chatLineSpacing(), o.chatWidth(),
                        o.chatHeightFocused(), o.chatHeightUnfocused(), o.chatDelay()),
                section("Assist", o.autoSuggestions(), o.hideMatchedNames(), o.narrator(),
                        o.saveChatDrafts(), o.reducedDebugInfo()));
        return new VantaSettingsPage(parent, "Chat", "Preview updates as you change it", MenuIcons.Icon.CHAT, 0xFF6BDC8B,
                List.of(new Tab("", with(sections, vanilla))), 210, false, 2) {
            @Override
            protected void drawSide(GuiGraphicsExtractor g, int x, int y, int w, int h, float a) {
                VantaText.draw(g, "Preview", x, y + 4, 12, VantaText.withAlpha(tint, a), Weight.BOLD);
                double opacity = options().chatOpacity().get();
                double background = options().textBackgroundOpacity().get();
                double scale = options().chatScale().get();
                String[] lines = {"<Dropper> anyone up for a run?", "<Vanta> new lobby just dropped", "[Server] Day 12 begins", "<Dropper> brb"};
                int lineH = (int) Math.round(14 * (0.8 + scale * 0.5));
                int top = y + 28;
                int boxH = lines.length * lineH + 10;
                VantaUiTheme.fillSquircle(g, x, top, w, boxH, 8, VantaText.withAlpha(0xFF000000, (float) (0.15 + 0.7 * background) * a));
                float size = (float) (10 * (0.8 + scale * 0.5));
                for (int i = 0; i < lines.length; i++) {
                    VantaText.draw(g, VantaText.fit(lines[i], size, Weight.REGULAR, w - 12), x + 6, top + 5 + i * lineH + lineH / 2.0f,
                            size, VantaText.withAlpha(0xFFFFFFFF, (float) (0.25 + 0.75 * opacity) * a), Weight.REGULAR);
                }
            }
        };
    }

    // ------------------------------------------------------------------ accessibility: one wide column

    private static VantaSettingsPage accessibility(Screen parent, Screen vanilla) {
        Options o = options();
        List<Section> sections = List.of(
                section("Narrator", o.narrator(), o.narratorHotkey()),
                section("Readability", o.showSubtitles(), o.highContrast(), o.highContrastBlockOutline(), o.textBackgroundOpacity(),
                        o.backgroundForChatOnly(), o.chatOpacity(), o.chatLineSpacing(), o.chatDelay(), o.notificationDisplayTime()),
                section("Motion and effects", o.bobView(), o.damageTiltStrength(), o.glintSpeed(), o.glintStrength(), o.hideLightningFlash(),
                        o.darknessEffectScale(), o.fovEffectScale(), o.screenEffectScale(), o.rotateWithMinecart()),
                section("Menus", o.menuBackgroundBlurriness(), o.panoramaSpeed(), o.darkMojangStudiosBackground(), o.hideSplashTexts()),
                section("Input", o.autoJump(), o.toggleCrouch(), o.toggleSprint()));
        return new VantaSettingsPage(parent, "Accessibility", "Readability, motion and comfort", MenuIcons.Icon.INFO, 0xFF4CD7D0,
                List.of(new Tab("", with(sections, vanilla))), 0, false, 1);
    }

    // ------------------------------------------------------------------ mouse: sensitivity gauge

    private static VantaSettingsPage mouse(Screen parent, Screen vanilla) {
        Options o = options();
        return new VantaSettingsPage(parent, "Mouse", "Sensitivity and scrolling", MenuIcons.Icon.MOUSE, 0xFFFFA64D,
                List.of(new Tab("", with(List.of(
                        section("Aim", o.sensitivity(), o.invertMouseX(), o.invertMouseY(), o.rawMouseInput(), o.allowCursorChanges()),
                        section("Scrolling", o.mouseWheelSensitivity(), o.discreteMouseScroll(), o.touchscreen())), vanilla))),
                170, false, 1) {
            @Override
            protected void drawSide(GuiGraphicsExtractor g, int x, int y, int w, int h, float a) {
                VantaText.draw(g, "Sensitivity", x, y + 4, 12, VantaText.withAlpha(tint, a), Weight.BOLD);
                double level = options().sensitivity().get();
                int size = Math.min(w, 120);
                int cx = x + w / 2;
                int cy = y + 40 + size / 2;
                VantaUiTheme.outlineSquircle(g, cx - size / 2, cy - size / 2, size, size, size / 2, VantaText.withAlpha(0xFFFFFFFF, 0.16f * a), 2);
                int dots = 12;
                for (int i = 0; i < dots; i++) {
                    double angle = Math.toRadians(135 + 270.0 * i / (dots - 1));
                    int dx = (int) Math.round(Math.cos(angle) * (size / 2 - 10));
                    int dy = (int) Math.round(Math.sin(angle) * (size / 2 - 10));
                    boolean lit = i / (double) (dots - 1) <= level;
                    VantaUiTheme.fillSquircle(g, cx + dx - 3, cy + dy - 3, 6, 6, 3,
                            VantaText.withAlpha(lit ? tint : 0xFF333436, a));
                }
                VantaText.drawCentered(g, Math.round(level * 200) + "%", cx, cy, 20, VantaText.withAlpha(0xFFFFFFFF, a), Weight.BOLD);
            }
        };
    }

    // ------------------------------------------------------------------ skin: card pinned right, avatar stays in the lobby

    private static VantaSettingsPage skin(Screen parent) {
        Options o = options();
        List<Supplier<AbstractWidget>> parts = new ArrayList<>();
        for (PlayerModelPart part : PlayerModelPart.values()) {
            parts.add(() -> CycleButton.onOffBuilder(o.isModelPartEnabled(part))
                    .create(0, 0, 150, 22, Component.literal(pretty(part.name())),
                            (button, value) -> o.setModelPart(part, value)));
        }
        List<Section> sections = List.of(new Section("Layers", parts), section("Hand", o.mainHand()));
        return new VantaSettingsPage(parent, "Skin", "Layers show on your character right away", MenuIcons.Icon.PROFILES, 0xFFB38CFF,
                List.of(new Tab("", sections)), 0, true, 1);
    }

    // ------------------------------------------------------------------ video: tabs

    private static VantaSettingsPage video(Screen parent, Screen vanilla) {
        Options o = options();
        List<Section> graphics = List.of(
                section("Preset", o.graphicsPreset()),
                section("Quality", o.ambientOcclusion(), o.cloudStatus(), o.cloudRange(), o.particles(), o.mipmapLevels(),
                        o.weatherRadius(), o.textureFiltering()),
                section("Detail", o.entityShadows(), o.entityDistanceScaling(), o.biomeBlendRadius(), o.cutoutLeaves(),
                        o.improvedTransparency(), o.chunkSectionFadeInTime()));
        // As in vanilla, the anisotropy level only applies to anisotropic filtering.
        Supplier<AbstractWidget> anisotropy = of(o.maxAnisotropyBit());
        graphics.get(1).controls().add(() -> {
            AbstractWidget widget = anisotropy.get();
            widget.active = o.textureFiltering().get() == TextureFilteringMethod.ANISOTROPIC;
            return widget;
        });
        List<Section> performance = List.of(
                section("Distance", o.renderDistance(), o.simulationDistance(), o.prioritizeChunkUpdates()),
                section("Frame rate", o.framerateLimit(), o.enableVsync(), o.inactivityFpsLimit()));
        List<Section> display = List.of(
                section("Window", o.fullscreen(), o.guiScale()),
                section("Picture", o.gamma(), o.fov(), o.bobView(), o.vignette(), o.attackIndicator(), o.showAutosaveIndicator(),
                        o.menuBackgroundBlurriness(), o.screenEffectScale(), o.fovEffectScale()));
        // Built last, so "More" only holds what no tab above has.
        List<Tab> tabs = List.of(new Tab("Graphics", graphics), new Tab("Performance", performance),
                new Tab("Display", with(display, vanilla)));
        return new VantaSettingsPage(parent, "Video", "Graphics, performance and display", MenuIcons.Icon.GAUGE, 0xFF39C6F4,
                tabs, 0, false, 2) {
            private Object preset = o.graphicsPreset().get();
            private Object filtering = o.textureFiltering().get();

            @Override
            public void tick() {
                super.tick();
                // Changing one of these rewrites other options, so the rows are rebuilt once the drag ends.
                if (!isDragging() && (preset != o.graphicsPreset().get() || filtering != o.textureFiltering().get())) {
                    preset = o.graphicsPreset().get();
                    filtering = o.textureFiltering().get();
                    refresh();
                }
            }

            @Override
            public void onClose() {
                minecraft.getWindow().changeFullscreenVideoMode();
                super.onClose();
            }
        };
    }
}
