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

## Module split (staged, not done)
Target modules `vanta-api`, `VantaConfig`, `VantaQoL`, `VantaHUD` are **not** separate Gradle modules yet. Today they are package boundaries inside one Loom project: `api`, `client.gui` (config UI), `client.feature` (QoL), `client.hudeditor` + `api.hud` (HUD). Splitting needs the Minecraft-dependent HUD API moved out of `api`, which is a separate change.

## Not implemented
Keybind registration for third-party features (the descriptor carries only `defaultKeybind` metadata; built-ins keep `FeatureKeybinds`), custom UI components, Mod Menu routing/vanilla fallback screen, config migration of persisted data (nothing persisted changed in this step).
