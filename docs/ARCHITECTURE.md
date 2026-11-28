# AllDrops — Architecture

Client-only Fabric mod that maintains a **rare-drop collection book** and fills it from live Hypixel chat (and a few GUI events).

## Modules

```
alldrops/
  data/          # shipped JSON catalogs (categories + entries)
  detect/        # chat + screen parsers → DropEvent
  progress/      # profile-scoped obtained map + persistence
  gui/           # CollectionScreen, tabs, item cells, animations
  util/          # skyblock check, text strip, item resolve
```

## Data flow

```
Hypixel chat / chest screen
        │
        ▼
  DropDetector (regex + category rules)
        │ DropEvent(id, displayName, source, rarityTitle)
        ▼
  ProgressStore.markObtained(profileId, id)
        │
        ├─► toast / particles (fun feedback)
        └─► CollectionScreen reads ProgressStore + Catalog
```

## Catalog schema

See `data/drops/schema.json` and category files under `data/drops/`.

Each entry:

- `id` — SkyBlock internal name (NEU / Hypixel), e.g. `JUDGEMENT_CORE`, `DYE_NYANZA`
- `name` — display name
- `category` — tab key
- `rarity` — COMMON…MYTHIC (item rarity, not chat title)
- `sources` — short obtain hints
- `detect` — optional overrides (`chatAliases`, `patterns`)

## Detection strategy

1. **Generic Magic Find drop** → resolve display name → catalog id (alias map).
2. **Dye WOW line** → dye name → `DYE_*` id; require local player.
3. **Rare crop** → crop name → farming ids.
4. **Pet DROP/CATCH** → pet name + rarity color → pet id.
5. **Dungeon chests** (phase 2+) → parse opened chest contents for catalog hits.

Unresolved drops go to a debug log / “Unknown rare drops” list so the catalog can grow.

## Persistence

`config/alldrops/progress.json`:

```json
{
  "profiles": {
    "<profileId>": {
      "obtained": {
        "JUDGEMENT_CORE": { "at": 1730000000000, "count": 1 }
      }
    }
  }
}
```

## GUI

- `/alldrops` or keybind opens `CollectionScreen`
- Tabs = categories + Overview
- Grid of item cells; hover shows source + first-obtained time
- Filter: All / Missing / Obtained; search box
- Visual language: deep teal + gold accent (SkyBlock loot-book vibe), textured panel, rarity-colored glows on obtained cells — avoid generic purple AI look

## Build target

- Minecraft **26.2**, Fabric Loader, Fabric API, Kotlin
- Java **25** toolchain
- Split client source set (Fabric Loom)
