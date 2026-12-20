<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="branding/logo-dark.png">
    <img alt="Vanta Client" src="branding/logo-light.png" width="420">
  </picture>
</p>

<p align="center">A clean, fast Fabric client for Minecraft 1.21.11.</p>

Vanta Client replaces the vanilla menus with a minimal interface, adds a set of HUD overlays and quality-of-life mods, and exposes a small API so other mods can plug into the same menu.

<p align="center">
  <img src="docs/images/title.png" width="49%" alt="Title screen">
  <img src="docs/images/setup.png" width="49%" alt="First-run setup">
  <img src="docs/images/servers.png" width="49%" alt="Multiplayer list with server folders">
  <img src="docs/images/stats.png" width="49%" alt="Statistics with the last seven days of play time">
</p>

## What's in it

**Interface**
- Title screen built around a live lobby world, with a first-launch card that asks about the narrator.
- One menu for mods, integrations, profiles, keybinds, themes and preferences.
- Dark and light themes, four accent colours, adjustable panel opacity and UI scale.
- Custom loading screen instead of the Mojang one.
- Multiplayer list with live status, server icons and player counts. Group servers into folders, filter by folder, and sort by saved order, recent, name, players or ping.
- Play time stays on your computer: the title screen shows how long you played this week and Statistics charts the last seven days.

**HUD**
- Drag-and-drop HUD editor with a library of every registered HUD (built-in and from the API). Nothing shows on screen until you place it.
- Per-element scale, grid and snap, saved positions, optional backgrounds (off by default).
- Movable vanilla HUD parts: hotbar, crosshair, health, armor, hunger, air, effects, boss bar, scoreboard, experience and jump bars.
- Built-in HUDs: FPS, ping, CPS, keystrokes, armor, totem counter, potion effects, debug and performance.

**Mods**
- Fullbright, zoom, motion blur, nametag utilities, saturation display, low fire and explosion-effect controls.
- Chat timestamps, OG animations, double-tap sprint controls, fly boost.
- Chat Tools: Ctrl+F in chat searches every line received this session (wrap the search in `/slashes/` for a regular expression, click a line to copy it), identical lines in a row merge into one with a count, and the chat history can be raised from 100 to 1000 lines.
- First-run setup picks a video preset from how fast the menu runs on your computer and how much memory Minecraft has, then HUDs and gameplay features. Preferences > Performance shows live memory use, advises raising or lowering the heap, and gives the JVM argument to copy. A memory notice appears in game at most once every two days, and a low frame rate over a minute and a half suggests the Performance preset at most once a week. Both can be switched off.
- Next and previous profile keys switch saved profiles without opening the menu. Both are unbound by default.
- Anchor and crystal optimizers, a performance optimizer that adapts entity draw distance under load, and opt-in CrashPatch diagnostics.
- Every mod can be toggled on its own and optionally bound to a key under Keybinds. Shortcuts are unbound by default.

**Mod library**
- Lists installed Fabric mods and opens Mod Menu or Vanta addon settings.
- Modrinth browser for finding and installing compatible mods with their dependencies. The optional "Enable now" path is experimental; restart Minecraft after changing a mod JAR.

## Install

1. Install Fabric Loader for Minecraft 1.21.11 and Fabric API in any launcher, including the Vanta Launcher.
2. Download the Vanta Client JAR for your system and put it in `.minecraft/mods`:
   `windows-x86_64`, `windows-aarch64`, `macos-x86_64`, `macos-aarch64`, `linux-x86_64`, `linux-aarch64` or `linux-aarch32`.
3. Start the game and open Vanta with its GUI key.

Each build embeds the WebRTC native runtime for one platform, so keep only one variant in the mods folder. Java 21 is required; Mod Menu is optional.

## For mod authors

Register settings, features and HUD elements through the public API: [docs/API.md](docs/API.md). Features can ship their own icon, and API HUDs appear in the editor library automatically.

## Project layout

The root project is the platform: API, menus, HUD editor and mixins. Smaller Gradle modules sit beside it.

| Module | Purpose |
|---|---|
| `vanta-api` | Public API, no Minecraft dependency |
| `vanta-nvg` | Vector UI renderer: NanoVG on OpenGL, a Blaze3D renderer (`VgGpu`) on every other backend such as VantaBoost's Vulkan one; `-Dvanta.nvg.blaze=true` forces the Blaze3D path on OpenGL |
| `vanta-ui` | Layout runtime and components |
| `vanta-config` | Settings and preferences |
| `vanta-qol` | Quality-of-life mods |
| `vanta-hud` | Built-in HUD elements |

Details: [docs/architecture/FEATURE-REGISTRY.md](docs/architecture/FEATURE-REGISTRY.md).

## Building

Java 21, Fabric Loom, Mojang mappings.

```sh
./gradlew build
```

UI screenshots are captured by real client GameTests in CI: [docs/ui/SCREENSHOT_AUTOMATION.md](docs/ui/SCREENSHOT_AUTOMATION.md).

## Known limits

FarView, the distant-terrain renderer, is switched off and hidden. Its code is still in the repository but isn't registered as a feature.
