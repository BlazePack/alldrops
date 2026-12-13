# Shared price feed

Prices are fetched **once for everyone** instead of by every player's game.

```
GitHub Actions (every 2 hours)            every AllDrops player
scripts/prices/build_prices.py   ──►  prices.json on the  ──►  PriceStore downloads it
  Hypixel Bazaar                       "prices" release         (checks every 30 min)
  Coflnet lowest BIN + sales
```

- Workflow: `.github/workflows/prices.yml`, cron `17 */2 * * *`, plus manual runs and pushes that
  change the script. Scheduled runs only happen from the default branch (`main`).
- Output: `https://github.com/BlazePack/alldrops/releases/download/prices/prices.json`
  (`version`, `generatedAt`, `bazaarAt`, `auctionAt`, `problems`, `quotes` keyed by catalog id,
  each quote in the same shape as the mod's `PriceQuote`).
- Ids are mapped exactly like `core/PriceIds.kt`. Nothing is invented: items the markets
  don't price are left out.
- The mod falls back to asking Hypixel and Coflnet directly only when the feed can't be
  downloaded or is more than 5 hours old, or when the player turns the feed off in Settings.
- GitHub turns off scheduled workflows in a repository with no activity for 60 days. If prices
  stop updating, re-enable the workflow in the Actions tab.
