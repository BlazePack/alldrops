# AllDrops

Hypixel SkyBlock **rare-drop collection tracker** — a living checklist of slayer cores, dungeon chest loot, dyes, rare crops, fishing prizes, and more. Drops you get while playing stamp into the book.

## Status

Phase 1–2 foundation:

- Resource index for detection + GUI patterns → [`docs/RESOURCES.md`](docs/RESOURCES.md)
- Architecture → [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)
- Catalog (451 entries, generated from NEU-REPO) → [`data/drops/`](data/drops/), see [`docs/DATA_AND_PRICES.md`](docs/DATA_AND_PRICES.md)
- Fabric client with chat detectors and the RareTrack collection GUI
- Sorting and filtering → [`docs/SORTING.md`](docs/SORTING.md)
- Search, drop rates and acquisition history → [`docs/SEARCH_RATES_HISTORY.md`](docs/SEARCH_RATES_HISTORY.md)

## Tabs

Slayers · Dungeons (F1–F7, M1–M7, shared floor loot) · Dyes · Fishing · Mining · Farming · Diana · Bosses & Combat · Events · Other

## Build & download

- Minecraft **26.2**, Fabric, Kotlin
- Java **25** toolchain

```bash
./scripts/ship-jar.sh
```

That builds `build/libs/alldrops-*.jar` and copies a stamped copy into Cursor artifacts for download.

Also: every push runs GitHub Actions → **Build jar**, which publishes a rolling prerelease per branch:
`https://github.com/BlazePack/alldrops/releases/download/dev-<branch, / → ->/alldrops-<same>.jar`.

### In-game

- `/alldrops` or `/raretrack` — open the collection book
- Click a card to open its details (lore, sources, chance, live price); click outside or `Esc` to close. Right-click a card to mark it obtained by hand
- `/` or `Ctrl+F` searches every item; click a result to open it
- Keys: `Tab` / `Shift+Tab` sections · arrows, `PgUp`/`PgDn`, `Home`/`End` scroll · `S` / `Shift+S` sort · `R` reverse · `M` missing only · `Esc` back

### Where it works and what it saves

- Drops are only counted on Hypixel (`hypixel.net` and its subdomains). Settings has a testing-only switch to count them anywhere.
- Saves live in `config/alldrops/` (`progress.json`, `history.json`, `settings.json`), each with a format `version`. A copy of them is kept once a day in `config/alldrops/backups/` for the last 7 days.
- Vincent's yearly dyes and drop-rate modifiers are downloaded from this repo's `main` branch every 6 hours (cached in `config/alldrops/remote/`, jar copy as fallback). See [`docs/SEARCH_RATES_HISTORY.md`](docs/SEARCH_RATES_HISTORY.md).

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
