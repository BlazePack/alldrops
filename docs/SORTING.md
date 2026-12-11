# Drop sorting

The drop grids (Overview and every category page) share one sort engine:
`src/main/kotlin/com/blazepack/alldrops/core/DropSorter.kt`. It has no Minecraft
dependencies, so it is unit tested in `src/test/kotlin/.../DropSorterTest.kt`.

## In game

| Control | What it does |
|---|---|
| **Sort: Name** chip, left-click / `S` | Next sort key |
| **Sort: Name** chip, right-click / `Shift+S` | Previous sort key |
| **↑ / ↓** chip / `R` | Reverse direction |
| **All items / Missing only** chip / `M` | Show only drops you still need |
| Right-click a card | Mark or unmark it obtained (for drops chat can't detect, like dungeon chest loot) |

The choice is saved in `config/alldrops/settings.json` (`sortKey`, `sortDirection`) and is shared
by every grid, so it survives switching tabs and restarting the game.

## Keys and their rules

| Key | Default direction | Notes |
|---|---|---|
| `NAME` | A → Z | Case-insensitive, natural numbers ("Rune 2" before "Rune 10") |
| `RARITY` | Highest first | Unknown rarity ranks lowest |
| `PRICE` | Most valuable first | Unknown / 0 / NaN prices always last |
| `COUNT` | Most obtained first | Not obtained counts as 0 |
| `DATE` | Newest first-obtain first | Never obtained always last |
| `STATUS` | Missing first | Obtained after |
| `CATALOG` | Shipped catalog order | Order of `data/drops/index.json` + category files |

Picking a key resets the direction to its default. Every key falls back to name order and then
catalog position, so the result is fully deterministic: the same data always gives the same order,
whatever order the input was in.

## Using it in code

```kotlin
import com.blazepack.alldrops.core.*

// 1. Describe what to sort by (immutable).
val spec = SortSpec(SortKey.PRICE)            // Price, descending (the key's default)
val cheapestFirst = spec.reversed()           // Price, ascending
val next = spec.nextKey()                     // Count, descending

// 2. Sort any list by telling the sorter how to read each item's fields.
val sorted: List<DropEntry> = DropSorter.sort(entries, spec) { e ->
    DropSortFields(
        name = e.safeName,
        rarity = Rarity.parse(e.safeRarity),
        price = PriceStore.get(e.safeId).takeIf { it > 0 },   // null = unknown
        count = ProgressStore.get(e.safeId)?.count ?: 0,
        obtainedAt = ProgressStore.get(e.safeId)?.at,          // null = never obtained
        catalogIndex = DropCatalog.indexOf(e.safeId),
    )
}
```

The field lambda runs exactly once per item (decorate, sort, undecorate), so sorting n drops is
n store lookups plus an O(n log n) stable sort. In the GUI, `DropListModel` caches the sorted list
and only re-sorts when the filter, the sort, progress, prices or the catalog change, instead of
every frame.

## Adding a sort key

1. Add the constant to `SortKey` with its label and default direction.
2. Add its comparator to the `when` in `DropSorter.comparator`. Use `missingLast` if some items
   have no value.
3. Add a test in `DropSorterTest` covering both directions and the missing-value case.
