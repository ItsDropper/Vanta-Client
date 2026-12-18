# Vanta Client

A clean, fast Fabric client for Minecraft 1.21.11. It replaces the vanilla menus with one minimal interface and adds the overlays and quality-of-life mods most players install separately.

![Title screen](https://raw.githubusercontent.com/ItsDropper/vanta-client/main/docs/images/title.png)

## What you get

- **Menus** - a title screen built on a live world, one menu for mods, profiles, keybinds and themes, a multiplayer list with server folders, and a Statistics page with your last seven days of play time. Play time never leaves your computer.
- **HUD editor** - drag HUDs into place, snap them to a grid and scale each one. Nothing shows until you place it.
- **Quality of life** - Fullbright, zoom, chat search (Ctrl+F), merged duplicate chat lines, chat timestamps, 1.8 animations, low fire, double-tap sprint and more. Every mod toggles on its own.
- **First-run setup** - picks a video preset from how fast the menu runs on your computer and how much memory Minecraft has, then lets you choose HUDs and gameplay features. Nothing changes until you finish.
- **Memory and frame-rate advice** - Preferences > Performance shows live memory use and the JVM argument to copy. In-game notices are rare (memory at most every two days, frame rate at most weekly) and can be turned off.
- **Profiles** - save a whole setup and switch with a key.

![Setup](https://raw.githubusercontent.com/ItsDropper/vanta-client/main/docs/images/setup.png)

## Install

1. Install Fabric Loader for 1.21.11 and Fabric API.
2. Put one Vanta Client JAR for your system in `mods`. Each file embeds the networking runtime for one platform, so keep only one.
3. Press the Vanta key in game (M by default; change it in Keybinds).

Java 21 is required. Mod Menu is optional.

## Links

- Source and issues: https://github.com/ItsDropper/vanta-client
- Mod authors can add settings and HUDs through the public API: docs/API.md in the repo.
