# Feature registry architecture

Baseline: client `1dd92dd` (main) before this change. VantaLoader (`vantaloader/`) is out of scope and untouched.

## Audit (before)
- `FeatureRegistry.FEATURES`: hard-coded list of 26 `Feature` singletons.
- `SettingRegistry` (UI package): hard-coded `if (feature == X)` blocks building widget settings; **no defaults, no validation, no metadata**.
- `BuiltInIntegration`: registered only an on/off bool per feature as a `ModDescriptor` setting (a second, partial description).
- `ModDescriptor`/`SettingDefinition`: public API with typed settings but no features, groups, categories, keywords, units, reset or visibility.
- Three UI code paths rendered setting definitions (`ModSettingsPage`, `IntegrationsPage`, `VantaIntegrationSettingsScreen`).

## After
- `name.vantaclient.api.feature`: `FeatureDescriptor`, `SettingGroup`, `FeatureRegistry` (Minecraft-independent, unit tested).
- Identity: `ownerModId:featureId`. Duplicates are rejected (first wins) and recorded in `diagnostics()`. `registerAll` is atomic and checks ownership. Snapshots are immutable and ordered; `revision()` and listeners support UI refresh.
- `ModDescriptor.feature(...)`; `VantaClientApi.registerMod` registers features atomically (rolls the mod back on failure); `registerFeature`, `unregisterFeature`, `features()`.
- `SettingDefinition` gains `CHOICE`, `unit`, `advanced`, `keywords`, `visibleWhen`, `reset()`, `isModified()`.
- `BuiltInFeatures` is the single definition of built-in settings, with defaults from `DropperUtilsConfig.defaults()`. `SettingRegistry` is now an adapter for the legacy click GUI and HUD editor.
- The Mods page renders built-in and third-party features through one function (`ModSettingsPage.addSettingRows`).
- FarView is removed from the registry and therefore always off and hidden. Its classes remain as dormant code.

## Module layout
| Module | Kind | Contents |
|---|---|---|
| `vanta-api` | Gradle subproject, plain `java-library`, no Loom, no Minecraft | `ModDescriptor`, `VantaClientIntegration`, `feature.*`, `setting.*`, unit tests. Bundled into the Fabric jar with `include`. |
| `vanta-nvg` | Loom subproject (client-only) | `client.gui.nvg`: the NanoVG host and `Vg` command recorder. Depends only on Minecraft and LWJGL. Bundled with `include`. |
| `vanta-ui` | Loom subproject (client-only), depends on `vanta-nvg` | `client.gui.framework`, `client.gui.compose`, `VantaText`, `VantaFonts`: theme tokens, layout runtime and components. Reads user settings only through `UiPreferences`, which the client installs at startup. |
| `vanta-config` | Loom subproject (client-only), depends on `vanta-api` | `client.config` (config, preferences), `client.platform`. Depends on nothing else in the client. |
| `vanta-qol` | Loom subproject (client-only), depends on `vanta-config`, `vanta-api`, Fabric API | `client.feature` (all features, `FeatureRegistry`, `ProfileManager`) and `client.util` (the engines behind them: anchor optimizer, far view, performance controller). |
| `vanta-hud` | Loom subproject (client-only), depends on `vanta-config`, `vanta-qol`, `vanta-ui`, `vanta-nvg` | `client.hudeditor.HudElement`/`HudPosition` (the HUD element model) and the built-in HUD elements in `client.hud` (FPS, ping, CPS, keystrokes, armor, potion effects, totems, debug, performance, Minecraft layout parts). Packages are shared with the root project, which keeps `HudManager`, the editor screens and the HUD/background renderers. |
| root project (`dropperutils`) | Loom project | `VantaClientApi` (registry facade and HUD registration), `api.hud` (needs `GuiGraphics`), screens (`client.gui.*` other than the above), QoL features (`client.feature`), HUD editor (`client.hudeditor`), the Vanta HUD pack (`client.hudpack`). |

`vanta-api` cannot import Minecraft, so the compiler keeps the model and registry free of game types. Package names did not change, so addons and existing code compile unchanged.

`VantaClientApi` stays in the root project because it also registers HUD elements, whose interface renders with `GuiGraphics`. Moving it into `vanta-api` needs a Minecraft-free HUD abstraction first.

**Not separate modules yet:** VantaConfig, VantaQoL and VantaHUD remain packages of the root project. Splitting them means more Loom subprojects with their own mod ids and entrypoints, and a Minecraft-free HUD API; that is the next step.

The Fabric build no longer needs VantaLoader: the two loader entrypoint files and `vanta.mod.json` were removed from `src/`, and the loader API jar is resolved only for the separate `vantaloader` source set. `vantaloader/src` is untouched.

## Remaining feature items
- **Third-party keybinds**: `ThirdPartyFeatureKeybinds` creates a `KeyMapping` per toggleable feature (`key.<mod>.feature.<id>`), adds it to Minecraft's options at runtime, and reads the saved key back from `options.txt`. `defaultKeybind` is the initial key. Built-ins keep `FeatureKeybinds`.
- **Custom UI components**: `FeatureDescriptor.component(id)` plus `name.vantaclient.api.ui.FeatureComponents.register(owner, id, factory)`. The factory returns a `VantaUiNode`; a missing or failing factory shows a notice instead of breaking the page.
- **Mod Menu routing**: Vanta's own entry opens the Vanta menu; mods that registered settings or features and have no config screen of their own get a Mod Menu button that opens their Vanta page.
- **Vanilla fallback**: `FeatureFallbackScreen` is built from the same registry with vanilla widgets. `VantaSettingsScreen` switches to it if building the menu throws.
- **Config safety**: `ConfigBackups` (in `vanta-api`) keeps the earliest copy of `config.json` as `<name>.v<version>.bak` before migrations rewrite it, or before an older client would overwrite a newer config. The existing 24 typed migrations are unchanged, and no stored data changed shape.

## Not module-split
- **HUD editor:** the editor (`HudEditorScreen`, `HudManager`, `HudLibraryPanel`, `HudSettingsPanel`, `HudMouseHandler`, `RegisteredHudElement`) and the HUD/background renderers stay in the root project on purpose; they depend on the screens. The element model and built-in HUDs are in `vanta-hud`. `HudElement` no longer references the manager: the layout revision counter lives on `HudElement`.
- **Mixins:** each module owns the mixins for what it patches. `vanta-qol` has 12 (`vanta-qol.mixins.json`), `vanta-hud` has 3 (`vanta-hud.mixins.json`), each with its own refmap. The remaining 20 (lobby, title, pause, notifications, HUD rendering, motion blur) stay in the root project because they depend on root screens.
- **Layering:** the root project plays the OneConfig role (platform: API, config UI, HUD editor, menus), with `vanta-api`, `vanta-config`, `vanta-ui` and `vanta-nvg` beneath it. `vanta-qol` and `vanta-hud` are the content modules. They still sit below the root in the build graph; finishing the inversion means moving `Feature`, `FeatureRegistry` and `HudElement` into the platform and decoupling init (30 references), mixins (18), integration (13) and gui (16).

Cycles that were broken to make the cuts: `ProfileManager` moved from `config` to `feature` (it reloads feature configs); `MotionBlurRenderer` (needs mixin accessors) and `LobbyGradeRenderer` (needs lobby screens) moved to the new `client.render` package in the root project; `MotionBlurFeature` resets its renderer through a hook that the client installs at startup; the UI toolkit reads settings through `UiPreferences`.

## Not verified
The module jars loading under a real launcher (CI exercises them through the dev runtime only), keybind persistence across restarts, Mod Menu routing, the fallback screen and the component hook were compiled and built in CI but not exercised in a running game.
