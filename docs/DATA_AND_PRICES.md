# Catalog data, icons and prices

## Where the catalog comes from

`data/drops/*.json` is **generated** by `scripts/catalog/build_catalog.py` from the public
[NotEnoughUpdates-REPO](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO):

- `constants/rngscore.json`: RNG-meter drops for Catacombs F1–F7 / M1–M7 and every slayer.
- `items/*.json` `recipes[type=drops]`: mob drop tables with real drop chances.
- Each item's `displayname`, `lore`, `itemid` and wiki link go into `item_meta.json`,
  which the details view shows. Nothing in the catalog is hand-written flavour text.
- `scripts/catalog/dye_sources.py`: every dye's group and current chances, copied from the
  official wiki's [Dyes](https://hypixelskyblock.minecraft.wiki/w/Dyes) page (NEU's dye rates
  predate the Nov 2026 Magic Find rework). Dyes are grouped by how you get them; a group with
  only 1–2 dyes goes into "Other Dyes". When a new dye is added to the game, add it there from
  the wiki: the generator prints a warning for any dye it finds that is not listed.

Re-run after a SkyBlock update:

```bash
git clone --depth 1 https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO /tmp/neu
python3 scripts/catalog/build_catalog.py /tmp/neu
python3 scripts/catalog/fetch_icons.py   # only downloads icons that are missing
```

Rules the generator applies:

- Junk filter: common crafting materials and COMMON-rarity table drops are left out
  (pets and enchanted books are kept).
- Dungeon loot that drops on several floors (Recombobulator, Fuming Potato Book, …) goes in
  **Shared Floor Loot**; floor-specific loot goes in `Floor N · Boss`. Master Mode stars
  and skulls have their own subgroup.
- Ids that were wrong in the old hand-made catalog are listed in `index.json` `renamedIds`.
  On startup the mod moves saved progress and history from the old id to the new one.

## Icons

Bundled PNGs live in `src/client/resources/assets/alldrops/textures/icons/<id>.png`
(lower case, `;` → `_`), 64×64, from the Coflnet icon CDN. They are drawn scaled to the
slot size. An item with no PNG falls back to its vanilla material from `item_meta.json`
(e.g. a skull for attribute shards), then to a category item.

## Prices

| Market | Shown value | Source | Refresh |
| --- | --- | --- | --- |
| Bazaar | **Insta-sell** (what you get selling now); insta-buy shown beside it | Hypixel `/v2/skyblock/bazaar` | 5 min |
| Auction House | **Median of recent sales** (outlier resistant) | Coflnet `/api/item/price/<tag>` | hourly, 40 items per batch |
| Auction House fallback | Lowest BIN, labelled as such | Coflnet `/api/prices/neu` | 15 min |

- An item uses the Bazaar if Hypixel lists it there (enchanted books are looked up as
  `ENCHANTMENT_<NAME>_<LEVEL>`), otherwise the Auction House.
- There are **no hardcoded fallback prices**. Missing data shows "No market data".
- Every quote carries its source and update time; the Overview and Settings show
  "Prices: Bazaar 2m ago · AH 9m ago".
- Responses are cached in `config/alldrops/prices.json`. Ids the API rejects (404/400) are
  not asked for again; a 429 stops the current batch.

Known gaps: attribute shards have no price or icon in any public API, and runes only
have a lowest-BIN price when one is listed.
