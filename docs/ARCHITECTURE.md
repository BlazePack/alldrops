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

## Code layout (Dec 2026)

- `src/main/kotlin/.../core/` — pure Kotlin, no Minecraft types, unit tested under `src/test/kotlin`:
  `DropSorter` (see [SORTING.md](SORTING.md)), `Rarity`, `ChatDropParser` + `DropNames` (chat line parsing
  and name normalisation), `SafeFiles` (atomic writes, corrupt-file backups).
- `src/client/kotlin/.../gui/`
  - `RareTrackScreen` computes one `ScreenLayout` per frame from the scaled window size. Margins and
    the sidebar shrink on small windows; below a minimum size it shows a "lower your GUI scale" note.
  - Pages implement `RarePage.render(PageContext)` and register click targets in a `HitMap` while drawing.
    Clicks are resolved against what was drawn, so input can't drift from visuals.
  - `layout/` holds `Rect`, `Flow` (wrapping chip rows), `Grid` (responsive card columns) and `ScrollState`.
  - `DropGrid` + `DropListModel` are the shared toolbar, card grid, tooltip and cached sorted list.
  - The sidebar is built from `index.json` categories at runtime (`NavItem`), so it can't drift from the data.
  - `DetailView` is the expanded item view: it animates from the clicked card's rect to ~65% of the screen
    over a dimmed overlay, closes with the X, `Esc` or a click outside, and reverses smoothly mid-animation.
  - `ScrollState` eases toward its target each frame; page switches slide and fade in over 180 ms.
- Catalog, icons and price methodology: [DATA_AND_PRICES.md](DATA_AND_PRICES.md). Pure price-id mapping lives
  in `core/PriceIds.kt` (unit tested).
- Stores (`progress/`) write atomically, back up unreadable files as `<name>.corrupt-<time>` before starting
  empty, expose a `revision` counter for GUI caches, and report load problems on the Settings page.

## Animation

All motion goes through `gui/theme/Motion.kt`, timed per frame (`Motion.frame()` at the start of
`RareTrackScreen.extractRenderState`), so it runs at the same speed at any frame rate.

- `Motion.hover(key, hovered)`: eased 0..1 per widget, used for glows, lifts and colour fades.
- `Motion.smooth(key, target)`: values that glide (the sidebar's active highlight).
- Press ripples: `HitMap.click` starts one for every handled click (opt out with
  `ripple = false` for backdrops). They are drawn in two layers, page and details view, so a
  ripple never shows through the overlay above it.
- `Motion.appear(since, index)`: staggered rise-in for cards and group tiles.
- `CategoryBrowsePage` zooms a group card out to the page when it opens and back into the
  card on Back/Esc. Content drawn only as a transition backdrop drops its click targets
  (`HitMap.truncate`).
