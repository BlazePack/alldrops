# Search, drop rates and acquisition history

## Global search

The header search bar (`/` or `Ctrl+F` to focus) searches every item in the local catalog as
you type. No network requests are made. Matching is done by `core/ItemSearch.kt` (unit tested):

1. Exact name, then name prefix, then every typed word starting a word of the name.
2. Substring, aliases (e.g. "Enchanted Book (Chimera I)"), item id.
3. Group words: category, subgroup and floor codes, so `dye`, `voidgloom` and `f7` work.
4. Typos: each word may be 1 edit off (4–6 letters) or 2 edits off (7+ letters).

Use `↑`/`↓` and `Enter`, or click a result, to open its details. `Esc` clears the box, and a
second `Esc` leaves it.

## Drop Rates & Availability

`data/drops/modifiers.json` lists every modifier with its source and a confidence level:
**confirmed** (Hypixel patch notes or in-game text) or **community** (wiki only). They are
evaluated live by `core/DropModifiers.kt` against:

- **The Hypixel election API** (`/v2/resources/skyblock/election`, no key, refreshed every 20 min)
  for the current mayor, minister and perks. If it hasn't answered, perk modifiers show
  *status unknown*. If Jerry is mayor they also show unknown, because his rotating perks
  aren't in the API.
- **The SkyBlock calendar** (`core/SkyBlockCalendar.kt`) for the Fishing Festival (days 1–3),
  the Spooky Festival (Autumn 29–31) and Jerry's Workshop (Late Winter, or real-world December).
- **Vincent's yearly dyes** (2x / 3x), per SkyBlock year from the wiki. A year that isn't
  known shows *unknown*, never an earlier year's picks.

### Updating Vincent's dyes without a new jar

The mod downloads `data/drops/modifiers.json` from the repo's **main** branch
(`raw.githubusercontent.com/BlazePack/alldrops/main/data/drops/modifiers.json`) a few seconds
after launch and every 6 hours, caches the last good copy in `config/alldrops/remote/`, and
falls back to the copy inside the jar when offline (`rates/RemoteData.kt`, merged by
`DropModifiers.merge`). So each new SkyBlock year (every 5 days 4 hours) needs only this:

1. Read the new year's three dyes from the wiki (Vincent/Events/500s) or Vincent's menu in game.
2. Add them to the `vincent` map in `data/drops/modifiers.json`: the first two under `x2`, the third under `x3`.
3. Commit to `main`. Players pick it up within 6 hours or on their next launch.

Vincent years from the download and the jar are combined, so an old jar never loses years.
Bump `version` only when the modifier list itself changes shape; a download with a lower
`version` than the jar's copy only contributes Vincent years. Players can turn downloads off in Settings.

The modified chance is shown only when a modifier has a single documented multiplier.
Modifiers that depend on your own stats, such as Magic Find, Overbloom or the RNG Meter, are
explained without a made-up number. RNG Meter scores come from NEU's `rngscore.json`
(`data/drops/rng_meter.json`).

A modifier that only covers some of an item's sources (for example, a dye that drops from sharks
and from other sea creatures) is shown with those sources and never marks the item event-only.

Card badges: **×3** for a documented multiplier active now, **▲** for an active boost without a
fixed multiplier, and **LIVE** for an event-only item whose window is open now.

## Acquisition history by source

Hypixel's API keeps no record of where past drops came from (and profile data needs a personal
API key), so history can't be rebuilt after the fact. Tracking starts from this version.

When a drop line arrives (`RARE DROP!`, `RARE REWARD!` from dungeon chests, `PET DROP!`,
`RARE CROP!`, or a dye `WOW!` naming you), `detect/SourceTracker.kt` reads the sidebar scoreboard,
and `core/SourceResolver` decides the source:

| Situation | Recorded source |
| --- | --- |
| Inside the Catacombs, `(F5)` / `(M3)` / `(E)` | Floor 5 / Master Mode Floor 3 / Entrance |
| Croesus reward screen titled `… Catacombs - Floor V` (not verified in game yet) | that floor |
| Active slayer quest, item belongs to that boss (or lists it as a source) | e.g. Voidgloom Seraph IV |
| Anything else with a scoreboard area | the area, e.g. Crimson Isle |
| No scoreboard | Unknown source |

Buying, trading and crafting never send these chat lines, so they are never counted.
Right-click marks and drops from before tracking show as *Not recorded (manual or before tracking)*.
The same item from the same source within 2 seconds is counted once. Records are saved to
`config/alldrops/history.json` (atomic writes, up to 20,000 rows).

## Dungeon reward chests

Chest loot used to be counted only from the broadcast line
`RARE REWARD! <player> found a <item> in their <Tier> Chest!`. When you claim a chest yourself
Hypixel sends a different, indented line with no player name, `RARE REWARD! Recombobulator 3000`,
which the parser didn't match. That is why an M6 Recombobulator wasn't added. Both lines are
matched now (`ChatDropParser`).

The chest screen is also read directly (`detect/RewardChestWatcher`, `core/RewardChests`):

- A screen titled `<Tier> Chest` (in the dungeon) or `<Tier>` (Croesus), where Tier is
  Wood/Gold/Diamond/Emerald/Obsidian/Bedrock, is a reward chest. Clicking **Open Reward Chest**
  snapshots the catalog items inside it.
- Nothing is recorded on the click alone. A claim counts only once it is proven: the item's
  count in your inventory goes up, a `RARE REWARD!` line names it, or Hypixel says it went to your
  item stash. A click that isn't confirmed within 6 seconds (not enough coins, no key, already
  claimed) records nothing. Each item is recorded once per claim, even if both the inventory and
  the chat line confirm it.
- The floor comes from the scoreboard while you are in the dungeon. At Croesus it comes from the
  run you clicked (`The Catacombs` / `Master Mode The Catacombs`, lore `Floor VI`), kept for
  5 minutes. If neither is known the source reads "Dungeon chest (floor unknown)".

Enchanted books show as "Enchanted Book" with the enchantment on the first lore line; they are
looked up as `Enchanted Book (<first lore line>)`.

## SkyBlock profiles

Progress and history are kept per SkyBlock profile, from the `Profile ID: …` and
`You are playing on profile: …` lines Hypixel sends when you join SkyBlock or switch profiles.
The first time a real profile is seen, everything collected before profile detection existed
moves to it. Until a profile line has been seen, the mod uses the "default" profile.

## Notifications

When a drop is recorded the mod prints a `[RareTrack]` chat line (item, source, price, and NEW!
for a first unlock) and plays a sound. Both follow the Notifications and Sound settings.

## Item detail view (Dec 2026 redesign)

Two columns. Left: the item, large, spinning around its vertical axis (drawn as thin strips
with slight perspective so it reads as 3D; items without a bundled icon spin as a scaled vanilla
item), with name, rarity, collection status and the Mark/Remove button. Right: exactly four
sections: Market Price (existing Bazaar/AH quote), How to Get It (catalog sources, chances
stripped), Drop Rates (base odds, per-source chances when the catalog has them, live modifiers in
one or two lines; the RNG meter is left out) and Acquisition History.

Acquisition History is built by `core/AcquisitionGroups` from the history records:

- Up to `historyGroupThreshold` records (Settings, default 10) are listed one by one, newest
  first, with date/time, source and extra detail (chest tier, detection method).
- Above it they are grouped: by source key (floor + mode, slayer + tier, area) for most items,
  by play session (records under 3 h apart, labelled by day) for Diana and event items. Groups
  expand on click and page 50 records at a time. Group counts always add up to the records.
- Exact duplicate rows are dropped; rows without a source show as "Unknown"; a collection
  count above the record count is shown as "+N with no time or place".

History rows can be deleted from the History page (right-click twice); this also takes one off
the item's count.
