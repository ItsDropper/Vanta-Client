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
| root project (`dropperutils`) | Loom project | `VantaClientApi` (registry facade and HUD registration), `api.hud` (needs `GuiGraphics`), config UI (`client.gui`), QoL features (`client.feature`), HUD editor (`client.hudeditor`). |

`vanta-api` cannot import Minecraft, so the compiler keeps the model and registry free of game types. Package names did not change, so addons and existing code compile unchanged.

`VantaClientApi` stays in the root project because it also registers HUD elements, whose interface renders with `GuiGraphics`. Moving it into `vanta-api` needs a Minecraft-free HUD abstraction first.

**Not separate modules yet:** VantaConfig, VantaQoL and VantaHUD remain packages of the root project. Splitting them means more Loom subprojects with their own mod ids and entrypoints, and a Minecraft-free HUD API; that is the next step.

The Fabric build no longer needs VantaLoader: the two loader entrypoint files and `vanta.mod.json` were removed from `src/`, and the loader API jar is resolved only for the separate `vantaloader` source set. `vantaloader/src` is untouched.

## Not implemented
Keybind registration for third-party features (the descriptor carries only `defaultKeybind` metadata; built-ins keep `FeatureKeybinds`), custom UI components, Mod Menu routing/vanilla fallback screen, config migration of persisted data (nothing persisted changed in this step).
