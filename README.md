# AllDrops

Hypixel SkyBlock **rare-drop collection tracker** — a living checklist of slayer cores, dungeon chest loot, dyes, rare crops, fishing prizes, and more. Drops you get while playing stamp into the book.

## Status

Phase 1–2 foundation:

- Resource index for detection + GUI patterns → [`docs/RESOURCES.md`](docs/RESOURCES.md)
- Architecture → [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)
- Seed catalog (~189 entries) → [`data/drops/`](data/drops/)
- Fabric client scaffold with chat detectors + stub collection GUI

## Planned tabs

Slayers · Dungeons · Dyes · Farming · Fishing · Mining · Diana · Events

## Build

- Minecraft **26.2**, Fabric, Kotlin
- Java **25** toolchain
- `./gradlew build` (requires JDK 25)

## Commands (coming)

- `/alldrops` — open the collection book

## Inspiration

Patterns studied from open-source SkyBlock mods (SkyOcean, Skyblocker, SkyHanni, ravenAddons, NEU) — see the resources doc. Their code is not copied; chat formats and UX ideas are reimplemented under MIT.
