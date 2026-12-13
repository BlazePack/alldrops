# Changelog

All notable changes to AllDrops are listed here. Versions follow [semantic versioning](https://semver.org).

## [1.0.1] - 2026-12-13

### Fixed
- The 3D item in the details page sat too low and its bottom half was cut off. It's now centred and shown whole.
- Hovering an item card no longer clips its top border. The same fix applies to the group cards in each tab.

## [1.0.0] - 2026-12-13

First public release.

### The book
- 446 rare drops across ten tabs: Slayers, Dungeons, Dyes, Fishing, Mining, Farming, Foraging, Diana, Bosses & Combat and Events.
- Dyes grouped by how you get them, with sources and chances checked against the official wiki.
- Items grouped by where they drop inside each tab (slayer tier, dungeon floor, sea creature, and so on).
- Search with `/` or `Ctrl+F`, sorting, a missing-only filter and full keyboard controls.
- Item details page with a spinning 3D model, the current price, how to get it, drop chances and your own history with the item.
- Right-click a card to mark something you already had before installing.

### Detection
- Picks up `RARE DROP!` (and the VERY RARE / CRAZY RARE / INSANE / RNGESUS variants), `PET DROP!`, `RARE CROP!` and `RARE REWARD!` messages.
- Reads dungeon reward chests and Croesus, so chest loot without a chat line still counts.
- Remembers where each drop came from using the scoreboard.
- Progress is tracked per SkyBlock profile.
- Only counts drops on Hypixel.

### Prices and chances
- Bazaar insta-sell prices from the Hypixel API, auction prices from Coflnet sales (lowest BIN when there's not enough data).
- Shared price feed updated every two hours, so the mod doesn't hit the APIs from every player. Falls back to asking the APIs directly.
- Drop chances adjust for the current mayor, the SkyBlock calendar and events.
- Vincent's yearly dyes are downloaded, so new SkyBlock years don't need an update.

### History and stats
- Full drop log with time, source and value, plus a Stats page.
- Items you've had many times are grouped in the history (threshold is adjustable).
- History entries can be deleted.

### Safety and support
- Save files have a format version, are written safely, and are backed up once a day for the last 7 days.
- Damaged save files are kept as `.corrupt` copies instead of being overwritten.
- If the book hits an error it closes cleanly instead of crashing the game.
- `/alldrops report` and the Settings button save a bug report zip with only AllDrops' own log lines.

### Known issues
- Some drop messages and chest layouts haven't been seen in game yet (Croesus item names, stash messages). If something isn't detected, mark it by hand and send a bug report.
- No restore button for backups yet. Copy the files back from `config/alldrops/backups/` with the game closed.
