# AllDrops

Hypixel SkyBlock **rare-drop collection tracker** — a living checklist of slayer cores, dungeon chest loot, dyes, rare crops, fishing prizes, and more. Drops you get while playing stamp into the book.

## Status

Phase 1–2 foundation:

- Resource index for detection + GUI patterns → [`docs/RESOURCES.md`](docs/RESOURCES.md)
- Architecture → [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)
- Catalog (193 entries) → [`data/drops/`](data/drops/)
- Fabric client with chat detectors and the RareTrack collection GUI
- Sorting and filtering → [`docs/SORTING.md`](docs/SORTING.md)

## Planned tabs

Slayers · Dungeons · Dyes · Farming · Fishing · Mining · Diana · Events

## Build & download

- Minecraft **26.2**, Fabric, Kotlin
- Java **25** toolchain

```bash
./scripts/ship-jar.sh
```

That builds `build/libs/alldrops-*.jar` and copies a stamped copy into Cursor artifacts for download.

Also: every push runs GitHub Actions → **Actions → Build jar → Artifacts → `alldrops-jar`**.

### In-game

- `/alldrops` or `/raretrack` — open the collection book
- Hover a card for details (sources, price, odds); right-click it to mark obtained by hand
- Keys: `Tab` / `Shift+Tab` sections · arrows, `PgUp`/`PgDn`, `Home`/`End` scroll · `S` / `Shift+S` sort · `R` reverse · `M` missing only · `Esc` back

### Tests

```bash
./gradlew test
```

Covers the pure logic in `src/main/kotlin` (sorting, chat parsing, crash-safe saves).

### Testing deps

Put the jar in `.minecraft/mods/` with:

- Fabric Loader
- Fabric API
- Fabric Language Kotlin

## Inspiration

Patterns studied from open-source SkyBlock mods (SkyOcean, Skyblocker, SkyHanni, ravenAddons, NEU) — see the resources doc. Their code is not copied; chat formats and UX ideas are reimplemented under MIT.
