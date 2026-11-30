# Polyfrost research and Vanta comparison

Scope: architecture ideas only. OneConfig is LGPLv3 with Additional Terms; **no code or assets were copied**.
Research depth is stated per item. Anything not read is listed under "Not researched".

## 1. OneConfig (read: module layout, config API, entrypoints, README, licence)
Source: `Polyfrost/OneConfig` at commit `87939641bb` (2026-11-30).

- **Modules**: `config`/`config-impl`, `hud`, `ui`, plus platform modules. Public API lives in versioned packages (`org.polyfrost.oneconfig.api.<area>.v1`), so breaking changes get a new version package.
- **Config model**: a `Tree` of `Node`s; `Property` is the leaf with typed value, metadata and a backend. Annotation *collectors* (`PropertyCollector`) turn annotated fields into a tree, and `ConfigManager.collect(Object, id)` is the entry point.
- **Registration**: Fabric entrypoint `oneconfig:config` (`ConfigEntrypoint.registerConfigs(Context)`). Ownership is inferred from the config's class/mod, with `Context.register` for configs from libraries. Failures fall back to the mod's original screen.
- **Enable/disable**: `ModToggle` via entrypoint `oneconfig:toggle` (`ModToggle.of(getter, setter)`).
- **Persistence**: `ConfigManager` with file backends, profiles (create/clone/rename/delete/export, favourites, icons), migrations, change/registration listeners.
- **UI**: Compose-based (PolyCompose, Kotlin; needs Fabric Language Kotlin). Not usable by Vanta without adding Kotlin.
- **Licence**: LGPLv3 + Additional Terms: copying is out; ideas only.

## 2. PolyCompose, OneLauncher, DataStorageV2, OneClient (not read in depth)
Only repository layout and READMEs were looked at. No claims are made here beyond: PolyCompose is the UI toolkit OneConfig depends on; OneLauncher/OneClient are the launcher and client distribution; DataStorageV2 is a shared data store. Treat any deeper statement as unverified.

## 3. Ideas
| Idea | Decision | Reason |
|---|---|---|
| Registry keyed by owner mod + id, ownership checked | **Adopt** | Prevents collisions and lets mods be unloaded cleanly. Implemented as `FeatureRegistry`. |
| Fabric entrypoint for registration | **Already have** (`vanta` entrypoint) | Extended to carry features. |
| Versioned API packages | **Adopt later** | `API_VERSION` already exists; add `.v2` packages only when a break is needed. |
| Per-mod toggle separate from settings | **Adopt** | `FeatureDescriptor.toggle`. |
| Failure isolation / fallback screen | **Adopt** | Discovery already isolates providers; fallback screen is a later phase. |
| Annotation-driven config trees | **Not adopt** | Reflection and a new config system; Vanta features already bind getters/setters. |
| Profiles with archive export | **Not now** | Vanta has its own Profiles page; out of scope here. |
| PolyCompose/Kotlin UI | **Not adopt** | Large dependency; Vanta has its own retained UI and NanoVG layer. |

## 4. Not researched
OneLauncher internals, DataStorageV2 formats, PolyCompose APIs, Polyfrost git history/deprecations.
