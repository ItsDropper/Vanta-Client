# Vanta Client Integration API

The public API is currently **version 1** and targets the Minecraft 1.21.11 Fabric client.

## Optional integration

Vanta Client is not a required dependency for an integrating mod. Declare it as an optional suggestion in your own `fabric.mod.json`:

```json
{
  "suggests": {
    "dropperutils": "*"
  }
}
```

At runtime, check that the mod is loaded before linking against the API:

```java
if (FabricLoader.getInstance().isModLoaded("dropperutils")) {
    // Register the integration from your client initializer.
}
```

The current mod id remains `dropperutils`; the repository and mod id have not yet been renamed.

## Registering a mod

```java
import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.VantaClientApi;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;

public final class ExampleClient implements ClientModInitializer {
    private boolean enabled = true;
    private int renderDistance = 12;

    @Override
    public void onInitializeClient() {
        if (!FabricLoader.getInstance().isModLoaded("dropperutils")) {
            return;
        }

        ModDescriptor descriptor = ModDescriptor.builder("examplemod", "Example Mod")
            .description("Example integration settings")
            .version("1.0.0")
            .setting(SettingDefinition.bool(
                "enabled", "Enabled", "Enable the feature",
                true, () -> enabled, value -> enabled = value
            ))
            .setting(SettingDefinition.integer(
                "render_distance", "Render Distance", "Maximum distance",
                12, 2, 32, () -> renderDistance, value -> renderDistance = value
            ))
            .build();

        VantaClientApi.registerMod(descriptor);
    }
}
```

The example fields are illustrative. A real integration should bind getters and setters to its own configuration model. The setter is responsible for persisting the changed value until Vanta Client's shared persistence contract is introduced.

## Automatic native integration discovery

Mods can register a provider using Fabric's `vanta` entrypoint. Vanta discovers
providers on the first client tick, after normal client initializers have run.
The descriptor ID must match the declaring Fabric mod ID. After the descriptor is accepted, Vanta calls the provider's optional `registerHudElements()` method so the same entrypoint can contribute movable HUDs.

Add the entrypoint to the integrating mod's `fabric.mod.json`:

```json
{
  "entrypoints": {
    "vanta": [
      "com.examplemod.client.ExampleVantaIntegration"
    ]
  }
}
```

Implement the provider:

```java
import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.VantaClientIntegration;
import name.vantaclient.api.setting.SettingDefinition;

public final class ExampleVantaIntegration implements VantaClientIntegration {
    private final ExampleConfig config = ExampleConfig.get();

    @Override
    public ModDescriptor createDescriptor() {
        return ModDescriptor.builder("examplemod", "Example Mod")
            .description("Configure Example Mod without leaving Vanta")
            .version("1.0.0")
            .setting(SettingDefinition.bool(
                "enabled", "Enabled", "Enable the mod",
                config.enabled(), config::enabled, config::setEnabled
            ))
            .build();
    }
}
```

The example assumes the mod has an initialized `ExampleConfig` API; adapt the
getter and setter names to its actual configuration model. Keep the provider
lightweight and do not perform I/O or start threads from `createDescriptor`.
The setting callbacks are invoked by the Vanta UI when the user reads or changes
a value. Persist changes in the mod's setter/configuration layer.

This entrypoint is additive to the manual `VantaClientApi.registerMod` route.
Use the entrypoint for normal startup integration. A mod that is successfully
session-hot-loaded can also register directly from its client initializer.

## Registering HUD elements

A Vanta integration can also contribute HUD elements to the shared HUD renderer and editor. Implement `VantaHudElement` and register it from `registerHudElements()` (or call `VantaClientApi.registerHud(modId, element)` from a client initializer):

```java
import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.VantaClientApi;
import name.vantaclient.api.VantaClientIntegration;
import name.vantaclient.api.hud.VantaHudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public final class ExampleVantaIntegration implements VantaClientIntegration {
    @Override
    public ModDescriptor createDescriptor() {
        return ModDescriptor.builder("examplemod", "Example Mod").build();
    }

    @Override
    public void registerHudElements() {
        VantaClientApi.registerHud("examplemod", new VantaHudElement() {
            @Override public String id() { return "status"; }
            @Override public String displayName() { return "Example status"; }
            @Override public int getWidth() { return Minecraft.getInstance().font.width("Ready"); }
            @Override public int getHeight() { return Minecraft.getInstance().font.lineHeight; }
            @Override public void render(GuiGraphics graphics) {
                graphics.drawString(Minecraft.getInstance().font, "Ready", 0, 0, 0xFFFFFFFF);
            }
            @Override public void onPositionChanged(float x, float y) {
                // Persist normalized GUI coordinates in the mod's config.
            }
            @Override public void onScaleChanged(float scale) {
                // Persist the Vanta editor scale in the mod's config.
            }
        });
    }
}
```

HUD render methods draw in local coordinates starting at `(0, 0)`. Vanta applies the registered element's normalized GUI position and editor scale. `getWidth()` and `getHeight()` must return the unscaled dimensions of the rendered content. `initialX()` and `initialY()` default to `0.05` (5% of the viewport); `initialScale()` defaults to `1.0`.

Registered elements appear in the HUD editor's **HUD library**, grouped under the registering mod's display name. Nothing is drawn until the user drags the element out of the library (or clicks its card) to place it; dropping it back on the library removes it. Once placed, it uses the normal hitbox, drag, selection, scale, centering and background systems. `isEnabled()` can still hide a placed element in game. Vanta stores the placement, position and scale of API HUDs itself, so they survive restarts; `onPositionChanged(x, y)` and `onScaleChanged(scale)` are still called if you want to mirror them. Call `unregisterHud(modId, elementId)` or `unregisterHuds(modId)` when removing registrations.

Mod IDs and HUD element IDs must match `[a-z0-9][a-z0-9_.-]{0,63}`. An element ID is unique within its owning mod; duplicate registrations throw `IllegalArgumentException`. Registry reads return an immutable snapshot sorted by mod ID and element ID.

## Supported setting definitions

- Boolean
- Bounded integer
- Bounded decimal
- Bounded string
- Enum

Each setting has a stable ID, display name, description, default value, and typed getter/setter. Numeric definitions reject values outside their declared range. Enum definitions expose their constant names as options.

## Registration rules

- Mod and setting IDs must match `[a-z0-9][a-z0-9_.-]{0,63}`.
- A mod ID can be registered only once. Duplicate registration throws `IllegalArgumentException`; it never silently replaces another integration.
- Setting IDs must be unique within their owning mod.
- Descriptors and their setting lists are immutable after construction.
- Registry reads return an immutable snapshot sorted by mod ID.
- Registration is safe from concurrent initializers.
- The settings descriptor API has no Minecraft or Fabric types in its public method signatures. The optional HUD API intentionally accepts Minecraft's `GuiGraphics` because HUD contributors draw into Vanta's live render pass.

## Compatibility policy

- Read `VantaClientApi.API_VERSION` to identify the API major version.
- Additive methods and setting types may be introduced within API version 1.
- Existing public method signatures and current setting semantics will not be changed incompatibly within API version 1.
- A future incompatible API will use a new major version and a migration period.

## In-game Vanta Client panel

The unified panel is opened from the Click GUI's **Settings** entry or through Mod Menu when Mod Menu is installed.

- **Settings** contains Vanta Client appearance preferences: accent colour, interface animations, compact layout, description visibility, and UI scale/spacing. Preferences are stored separately in `config/vanta-client.json`.
- **Mods** contains the built-in HUD, Visual, Combat, and Misc categories.
- The installed-mod library scans the active instance's `mods` directory and reads each JAR's Fabric metadata and optional icon. It distinguishes Fabric-loaded mods from session-hot-loaded candidates; listing a JAR does not execute it.
- Mods that register a `ModDescriptor` through the `vanta` entrypoint or `VantaClientApi.registerMod` expose their typed settings directly in the panel. The same provider can register `VantaHudElement` instances; those appear in Vanta's HUD editor and use the same drag/scale/background handling as built-in elements. The settings page is rendered by Vanta, not by Mod Menu. Every supported setting has a Reset action that writes its declared default through the integration's setter.
- Other installed mods are still listed. When Mod Menu is present, the panel can hand off to Mod Menu's own mod screen for configuration screens those mods provide.

## Built-in third-party adapters

Vanta includes a native integration for Skyboxify when it is installed. It is discovered through the same Fabric `vanta` entrypoint as external integrations and does not add Skyboxify or YACL as compile-time dependencies. The adapter binds directly to Skyboxify's public `SkyboxifyImpl` configuration API and exposes its boolean rendering options plus the texture-filtering enum in Vanta's native settings screen. Changes are persisted through Skyboxify's config handler.

This adapter is optional at runtime: without Skyboxify installed, the provider is simply absent from Fabric's entrypoint discovery. The adapter intentionally fails closed if Skyboxify's expected config API changes, rather than showing controls that do not actually update the mod.

Vanta also includes a native adapter for **uku's Armor HUD** on Minecraft 1.21.11. It binds to the mod's `ArmorHudMod.getManager()` and ukulib's `ConfigManager` API at runtime, without adding either mod as a compile-time dependency. The native page exposes its enable toggle, anchor/side/layout enums, slot visibility and style, durability display and warning thresholds, offsets, and HUD overlap behavior. Each change updates the live config object and calls `saveConfig()`. The adapter is registered as an optional `vanta` entrypoint and is not loaded when uku's Armor HUD is absent.


Adapters for other mods must be based on their actual public configuration APIs. A mod that ships only a proprietary settings screen or does not publish a configuration API cannot be converted into native Vanta controls safely by guessing at its internal fields. InventoryHUD+ does not publish source code or a documented integration API, so it remains accessible through its own settings entrypoint until its author exposes a stable config interface.

## Optional Mod Menu integration

Mod Menu is an optional compile-time API dependency and runtime suggestion, not a required dependency. Vanta Client implements `ModMenuApi` to expose its own settings screen. The panel uses Mod Menu's public helper to open its standard mods screen; it does not reflect into Mod Menu internals or attempt to call private config factories belonging to other mods.

## Experimental best-effort hot-load attempt

The Mods landing page includes **Try hot-load new mods**. It scans the active instance's `mods` directory for JARs that Fabric did not load and attempts to invoke their plain string-based `entrypoints.client` classes as `ClientModInitializer` instances.

This is an opt-in experiment, not a second Fabric Loader. It does not register discovered JARs as Fabric mod containers and cannot provide normal Fabric initialization semantics. The current preflight rejects JARs that declare Mixins, access wideners, custom language adapters, nested JARs, non-client environments, or common/server entrypoints. It requires Java client entrypoints with public no-argument constructors, declared either as strings or as objects using the default language adapter. Required dependencies must already be loaded or be included in the same candidate batch; candidates are ordered by their declared required dependencies, and Fabric version predicates (including alternative predicates) are checked against the actual loaded or candidate dependency version; the Java dependency is checked against the running JVM feature version. Candidates whose dependency version cannot be verified are skipped. Duplicate mod IDs and duplicate fully-qualified class names across candidate JARs are rejected.

Candidate JARs in one scan share a classloader so they can resolve classes from one another. During entrypoint invocation it is also installed as the thread context classloader, allowing common resource and ServiceLoader lookups to see candidate JARs. This is still not equivalent to Fabric's Knot classloading or mod resolution. The classloader uses Vanta Client's classloader as its parent, and parent-loaded classes take precedence.

Important limitations:

- It cannot apply Mixins or access wideners after startup.
- It does not load nested JARs, support custom entrypoint adapters, or register the JAR with Fabric Loader. Dependency version predicates are checked, but this is not a full Fabric mod-resolution pass: optional recommendations, conflicts, breaks, provides/aliases, and dependency overrides are not resolved.
- `FabricLoader.isModLoaded(id)` remains false for a hot-loaded JAR, and Fabric metadata/resource APIs will not treat it as a normal loaded mod.
- A mod initializer can mutate global state, start threads, or register callbacks that Vanta cannot undo. A failed attempt may leave partial side effects; restart Minecraft to return to a clean state.
- A successful invocation only means the declared client initializer returned without throwing. It is not proof that the mod is fully functional or that later resource lookups will work.
- Hot-loading executes arbitrary code from the selected JAR with the same permissions as Minecraft. Only attempt JARs from sources you trust.

Use this only as an experiment and expect many ordinary Fabric mods to be skipped or fail. Standard installation before launching Minecraft remains the supported path.

The runtime keeps a session-only list of successfully invoked hot-loaded client entrypoints, shown in the Mods landing-page result. It prevents a mod ID that was already attempted or successfully hot-loaded from being invoked again in the same session. A candidate skipped only because a required dependency is unavailable can be reconsidered on a later scan after that dependency becomes available.

## Current scope

The panel supports boolean, bounded integer, bounded decimal, bounded string, and enum controls for Vanta API integrations. Each control includes a Reset action that invokes the same setter with the definition's declared default value. Integration setters remain responsible for persisting their own values. Existing Mod Menu configuration screens remain third-party screens and are opened as such; Vanta cannot safely introspect arbitrary screen widgets and turn them into native controls. Mods need a Vanta integration provider (or a future dedicated adapter) for native rendering. Custom control renderers and shared third-party persistence are not implemented. HUD elements provide their own renderer and remain responsible for persisting the position and scale callbacks.


## Features

A feature is something the player can toggle and configure. Features are identified by `ownerModId:featureId`.

```java
FeatureDescriptor feature = FeatureDescriptor.builder("examplemod", "zoom", "Zoom")
    .description("Hold a key to zoom in")
    .category("Visual")
    .keywords("magnify")
    .toggle(() -> enabled, value -> enabled = value)
    .setting(SettingDefinition.decimal("factor", "Zoom factor", "", 3.0, 1.5, 8.0,
        () -> factor, value -> factor = value).unit("x"))
    .group(SettingGroup.builder("advanced", "Advanced").advanced(true)
        .setting(SettingDefinition.choice("curve", "Curve", "", List.of("Linear", "Eased"),
            "Eased", () -> curve, value -> curve = value)).build())
    .build();

VantaClientApi.registerMod(ModDescriptor.builder("examplemod", "Example Mod").feature(feature).build());
```

Rules: the feature owner must equal the mod id; duplicate keys throw `IllegalArgumentException` (first registration wins); setting ids are unique within a feature; setters persist their own values. `VantaClientApi.getRegisteredFeatures()` returns an immutable snapshot. See `docs/architecture/FEATURE-REGISTRY.md`.

### Custom components, keys and fallback

- `FeatureDescriptor.builder(...).component("chart")` references a custom component; register its factory with `FeatureComponents.register("examplemod", "chart", context -> node)`.
- A feature with a toggle gets a key binding (initial key from `defaultKeybind`, e.g. `key.keyboard.z`). The player can rebind it on the Keybinds page or in Controls.
- `VantaClientApi.unregisterMod(modId)` removes a mod and all of its features.

## Feature icons

A feature can ship a PNG icon that the Mods page draws on its tile. Set it with `FeatureDescriptor.builder(...).icon("/assets/yourmod/icons/zoom.png")`, a classpath path to a square PNG of at least 64 px with transparent corners. Built-in features override `Feature.getIconResource()`; the default is `/assets/vanta/feature_icons/<name>.png`. A feature without an icon gets a neutral tile.
