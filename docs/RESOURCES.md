# AllDrops — Resource Index

Curated references for building a Hypixel SkyBlock **rare-drop collection tracker**: GUI patterns, chat detection, item IDs, and drop catalogs.

---

## Target stack

| Piece | Choice | Why |
| --- | --- | --- |
| Loader | **Fabric** (client-only) | Matches SkyOcean, Skyblocker, Firmament |
| Language | **Kotlin** (+ small Java mixins if needed) | SkyOcean / SkyHanni style; cleaner chat parsers |
| Minecraft | **26.2** (also track 26.3) | Current Skyblocker / SkyOcean targets |
| Java | **25** | Required by modern Fabric Loom for 26.x |
| Config | YACL or Cloth Config | Standard SkyBlock mod UX |
| Item data | NEU-REPO + Hypixel API | Canonical internal names + display names |

---

## Open-source mods to study

### Drop detection & alerts

| Mod | Repo | What to steal (ideas, not code dump) | License note |
| --- | --- | --- | --- |
| **Skyblocker** | [SkyblockerMod/Skyblocker](https://github.com/SkyblockerMod/Skyblocker) | `RareDropSpecialEffects.java`, `DyeSpecialEffects.java` — chat regex for `RARE/VERY RARE/CRAZY RARE/INSANE DROP!` and `WOW! … found a … Dye!` | LGPL-3.0 |
| **SkyHanni** | [SkyHanniStudios/SkyHanni](https://github.com/SkyHanniStudios/SkyHanni) | `RareDropMessages.kt`, `RareCropTracker.kt` — pet drops, enchanted books, `RARE CROP!` / `VERY RARE CROP!` | LGPL-2.1 |
| **ravenAddons** | [raaaaaven/ravenAddons](https://github.com/raaaaaven/ravenAddons) | `DropFeatures.kt` — richest drop-title regex (multi-drop, color, subtitle / Magic Find) | Check repo |
| **NEU** | [NotEnoughUpdates/NotEnoughUpdates](https://github.com/NotEnoughUpdates/NotEnoughUpdates) | Chat listeners, SkyBlock scoreboard detection, item repo loading | LGPL |

### GUI / inventory screens (inspiration)

| Mod | Repo | What to steal |
| --- | --- | --- |
| **SkyOcean** | [meowdding/SkyOcean](https://github.com/meowdding/SkyOcean) | `SkyOceanScreen.kt`, `ItemSearchScreen.kt` — tabbed search UI, SkyBlock-native look, sprites under `assets/skyocean/textures/gui/` |
| **Firmament** | [FirmamentMC/Firmament](https://github.com/FirmamentMC/Firmament) | Item list / REI-adjacent browsing patterns |
| **Skyblocker** | same as above | Fancy party finder, museum HUD, radial menus |

### Key source files (bookmark these)

```
Skyblocker:
  src/.../special/RareDropSpecialEffects.java
  src/.../special/DyeSpecialEffects.java

SkyHanni:
  features/chat/RareDropMessages.kt
  features/garden/tracker/RareCropTracker.kt

ravenAddons:
  features/skyblock/DropFeatures.kt

SkyOcean:
  utils/SkyOceanScreen.kt
  features/item/search/screen/ItemSearchScreen.kt
```

---

## Chat message formats (detection contract)

Hypixel rare-drop chat is the **primary** signal. Strip formatting with `Component.getString()` / color strip, then match.

### Magic Find style (mobs / slayers / fishing / Diana / etc.)

```
RARE DROP! (Item Name) (+123% ✯ Magic Find)
VERY RARE DROP! Item Name (+45 ✯ Magic Find)
CRAZY RARE DROP! (Item Name)
INSANE DROP! Item Name
```

Skyblocker-style colorless regex (icons omitted):

```regex
^(?!.*:)(?:RARE|VERY RARE|CRAZY RARE|INSANE) DROP!\s+\(?(?<item>.+?)\)?(?:\s+\(\+\d+%? .* Magic Find\))?$
```

ravenAddons keeps color codes and multi-drops — use when you need rarity from `§` color:

```regex
^(?<title>(?<dropTypeColor>(?:§.)+)(?<dropType>[\w ]+[CD]ROP)! ...
```

(See DeepWiki / `DropFeatures.kt` for the full pattern.)

### Dye drops (separate format)

```
WOW! [MVP+] PlayerName found a Nyanza Dye!
WOW! PlayerName found an Aquamarine Dye #1,234!
```

Skyblocker:

```regex
WOW! (?:\[[A-Z+]+] )?(?<player>[A-Za-z0-9_]+) found (?:a|an) (?<dye>[A-Za-z ]+ Dye)(?: #[\d,]+)?!
```

Only count when `player` == local username.

### Farming / rare crops

```
RARE CROP! Cropie (+97)
VERY RARE CROP! Burrowing Spores
RARE CROP! Cane Knot (+137.6) (automatically donated)
```

```regex
(?:VERY )?RARE CROP! (?<crop>.+?)(?: .* )?
```

### Pets / fishing catch / other titles

| Prefix | Source |
| --- | --- |
| `PET DROP!` | Mob / RNG pet drops |
| `GOOD/GREAT/OUTSTANDING CATCH!` | Fishing pets |
| `You claimed a … Pet!` | Claim flows |
| Dungeon chest loot | Often **no** classic rare-drop line — parse chest GUI / open message instead |

### Drop rarity buckets (chat title ≠ item rarity)

Approximate effective-chance buckets (Magic Find adjusts which title you see):

| Chat title | Rough chance band |
| --- | --- |
| RARE DROP! | Occasional |
| VERY RARE DROP! | Rare / Extraordinary |
| CRAZY RARE DROP! | Pray RNGesus |
| INSANE DROP! | RNGesus Incarnate |

---

## Data sources for the master drop list

### Item databases

| Source | URL | Use |
| --- | --- | --- |
| **NEU-REPO items/** | https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO/tree/master/items | Per-item JSON: `internalname`, `displayname`, lore, recipes |
| **NEU dyes.json** | `constants/dyes.json` | Static + animated dye IDs / hex frames |
| **Hypixel API** | `GET https://api.hypixel.net/v2/resources/skyblock/items` | Official IDs (~5.6k items). **Custom dyes are incomplete here** — prefer NEU for dyes |
| **SkyHanni-REPO** | https://github.com/SkyHanniStudios/SkyHanni-REPO | Ready-made drop sets |

### SkyHanni-REPO constants (high value)

| File | Contents |
| --- | --- |
| `constants/ArmorDrops.json` | Rare crop armor drop chances |
| `constants/DianaDrops.json` | Mythological ritual drop IDs |
| `constants/GhostDrops.json` | Ghost sorrow/plasma/volta set |
| `constants/Slayer.json` | Slayer mob / XP structure |
| `constants/SlayerProfitTrackerItems.json` | Slayer loot economics |
| `constants/foraging/TreeGiftBonusDrops.json` | Foraging gifts |

### Wiki (human-readable catalogs)

| Page | URL |
| --- | --- |
| Dyes (full list + obtain methods) | https://hypixelskyblock.minecraft.wiki/w/Dyes |
| Magic Find / drop titles | https://hypixelskyblock.minecraft.wiki/w/Magic_Find |
| Dungeon Reward Chest | https://hypixelskyblock.minecraft.wiki/w/Dungeon_Reward_Chest |
| RNG Meters | https://hypixelskyblock.minecraft.wiki/w/RNG_Meters |
| Per-slayer pages | Revenant / Tarantula / Sven / Voidgloom / Inferno / Riftstalker |

Raw wiki text: append `?action=raw` to any page URL for scraping into JSON.

### Economy / rarity cross-checks

| Source | Use |
| --- | --- |
| SkyCrypt / Coflnet / SkyBlock AH APIs | Price / interest (optional) |
| Elite SkyBlock | Farming leaderboards (not required for drops) |

---

## Planned GUI tabs (collection book)

| Tab | Examples | Detection |
| --- | --- | --- |
| **Slayers** | Scythe Blade, Warden Heart, Judgement Core, Overflux, Digested Mosquito, Primordial Eye, dyes | Magic Find rare-drop chat |
| **Dungeons** | Necron’s Handle, Withers, Livid Dye, Necron Dye, music discs | Chest open + rare-drop chat |
| **Dyes** | ~70 custom dyes (static + animated) | `WOW! … found a … Dye` |
| **Farming** | Cropie, Squash, Fermento, Helianthus, pest feast drops, Burrowing Spores, Warty | `RARE CROP!` |
| **Fishing** | Radioactive Vial, Tiki Mask, Titanoboa Shed, rare sea creature loot | Magic Find rare-drop chat |
| **Mining / Hollows** | Ghost drops, Jade Dye (nucleus), corpse dyes | Chat + activity context |
| **Diana / Mytho** | Minos Relic, Chimera, Daedalus Stick, Mythological Dye | Magic Find + Diana list |
| **Pets** | PET DROP / CATCH lines for rare pets | Pet-specific patterns |
| **Events / Misc** | Spooky, gifts, Dark Auction dyes, visitor dyes | Mixed |

Progress model: each entry has `id`, `displayName`, `category`, `obtained: bool`, `firstObtainedAt`, `count`, optional `sourceHint`.

---

## Cool UX ideas (make it feel awesome)

1. **Collection-book frame** — SkyOcean-style textured panel, not a flat ImGui dump.
2. **Tab progress rings** — fill % per category on each tab.
3. **Unlock animation** — particle burst + stamp sound when a new entry completes (Skyblocker special effects as reference).
4. **Silhouette → color** — unobtained items as darkened silhouettes; obtained reveal rarity color.
5. **Recent drops ticker** — last 5 unlocks on the Overview tab.
6. **Share card** — copy `/alldrops` summary to clipboard for Discord.
7. **Profile-aware save** — key progress by SkyBlock profile ID (Hypixel `/profile` or scoreboard).

---

## Fabric / tooling references

- Fabric docs: https://docs.fabricmc.net/
- Example mod (26.3): https://github.com/FabricMC/fabric-example-mod
- Loom unobfuscated (26.1+): use `net.fabricmc.fabric-loom`, plain `implementation` (no Yarn remap)
- `ClientReceiveMessageEvents.ALLOW_GAME` — Fabric chat hook (Skyblocker pattern)
- DevAuth — offline Hypixel login for testing: https://github.com/DJtheRedstoner/DevAuth
- Hypixel Mod API / location: `net.hypixel:mod-api` (SkyOcean uses Hypixel maven)

---

## Legal / etiquette

- Treat other mods as **reference**, not copy-paste. Reimplement patterns; respect licenses (MIT/LGPL attribution where required).
- SkyOcean non-code assets are **All Rights Reserved** — do not reuse their textures.
- Client-side QoL only; no automation that violates Hypixel rules.
- Do not scrape player data from APIs in ways that violate ToS.

---

## Phase checklist

1. **Resources** ← this doc  
2. **Drop catalog** → `data/drops/*.json`  
3. **GUI** → tabbed collection screen  
4. **Detection → progress** → chat parsers write into save data that fills the GUI  
