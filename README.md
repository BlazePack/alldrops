<div align="center">

# AllDrops

A rare-drop collection book for Hypixel SkyBlock.

[![Release](https://img.shields.io/github/v/release/BlazePack/alldrops?label=release)](https://github.com/BlazePack/alldrops/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/BlazePack/alldrops/total)](https://github.com/BlazePack/alldrops/releases)
[![Minecraft](https://img.shields.io/badge/minecraft-26.2-green)](#requirements)
[![Fabric](https://img.shields.io/badge/loader-fabric-dbd0b4)](https://fabricmc.net)
[![License](https://img.shields.io/github/license/BlazePack/alldrops)](LICENSE)

**[Download](https://github.com/BlazePack/alldrops/releases/latest)** · [Changelog](CHANGELOG.md) · [Report a bug](https://github.com/BlazePack/alldrops/issues/new/choose)

</div>

AllDrops tracks every rare drop you get. It reads Hypixel's drop messages and reward chests, ticks the item off in a collection book and logs it. Open the book with `/alldrops`.

## Features

- **446 drops** across Slayers, Dungeons, Dyes, Fishing, Mining, Farming, Foraging, Diana, Bosses & Combat and Events
- **Automatic detection** from `RARE DROP!`, `PET DROP!`, `RARE CROP!`, `RARE REWARD!` and dungeon/Croesus chests
- **Live prices** from the Bazaar and recent Auction House sales
- **Drop chances** that follow the current mayor, calendar and events
- **History and stats** with time, source and value of every drop
- **Item details** with a 3D model, price, how to get it and your history
- Search, sorting, missing-only filter, per-profile progress

<!-- Screenshots: add images to docs/screenshots/ and list them here. -->

## Requirements

- Minecraft 26.2
- Fabric Loader 0.19.0+
- Java 25
- [Fabric API](https://modrinth.com/mod/fabric-api)
- [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin)

## Installation

1. Download `alldrops-<version>.jar` from [Releases](https://github.com/BlazePack/alldrops/releases/latest).
2. Put it in your `mods` folder with Fabric API and Fabric Language Kotlin.
3. Join Hypixel and type `/alldrops`.

To update, replace the old jar. Your progress is kept.

## Usage

| Input | Action |
|---|---|
| `/alldrops` | Open the book |
| `/alldrops report` | Save a bug report |
| Left-click a card | Item details |
| Right-click a card | Mark as found by hand |
| `/` or `Ctrl+F` | Search |
| `S` / `R` / `M` | Sort / reverse / missing only |
| `Tab`, arrows, `Esc` | Navigate, close |

Settings (notifications, sounds, 3D models, price source, data reset) are in the book's Settings tab.

Data is saved in `.minecraft/config/alldrops/`, with daily backups of the last 7 days in `backups/`.

## FAQ

**Is it allowed on Hypixel?**
It only reads chat and chest screens and draws its own menu. It doesn't automate anything. As with any mod, use it at your own risk.

**A drop wasn't detected.**
Right-click the card to add it, then [open an issue](https://github.com/BlazePack/alldrops/issues/new/choose) with the chat line.

**Does it work with other SkyBlock mods?**
It should. It only listens and doesn't change Hypixel's menus.

**Does it send my data anywhere?**
No. It only downloads public data (prices, mayor, Vincent's dyes). Your progress stays on your computer.

## Reporting bugs

Run `/alldrops report` in game. It saves a zip with your versions, mod list and AllDrops' own log lines, and links you to a new issue. Attach the zip there.

## Building

```bash
./gradlew build
```

Requires JDK 25. The jar is written to `build/libs/`. See [CONTRIBUTING.md](CONTRIBUTING.md) for how the data and releases work.

## License

The code is licensed under the [MIT License](LICENSE). Item textures, names and game data belong to Mojang and Hypixel and are not covered by it. See [NOTICE.md](NOTICE.md) for third-party data and credits.

AllDrops is not affiliated with Hypixel or Mojang.
