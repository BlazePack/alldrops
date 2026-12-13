# AllDrops

AllDrops is a client-side Fabric mod for Hypixel SkyBlock that keeps a collection book of every rare drop in the game. You play normally, and when something rare drops, the mod reads the chat message (or the reward chest), ticks it off in the book and writes it into your drop history. Open the book with `/alldrops` and you can see what you've found, what's still missing, what each item is worth right now and roughly how unlikely it was.

It started as a personal checklist for slayer and dungeon drops and grew into something closer to a proper tracker. Version 1.0 covers 446 items across ten tabs.

**[Download the latest release](https://github.com/BlazePack/alldrops/releases/latest)**

## Screenshots

There are no screenshots yet. They'll go here once the 1.0 build has been played with a bit.

<!-- Add images to docs/screenshots/ and link them here, for example:
![The collection book](docs/screenshots/book.png)
![Item details](docs/screenshots/details.png)
-->

## What it does

**The collection book.** Every tracked drop gets a card, sorted into tabs: Slayers, Dungeons (F1 to F7 and M1 to M7), Dyes, Fishing, Mining, Farming, Foraging, Diana, Bosses & Combat and Events. Inside a tab, items are grouped by where they come from, so Revenant drops sit together, Kuudra and Dungeon floors get their own groups, and so on. Dyes are grouped by how you get them (slayer, dungeon, fishing, event, shop, Fire Sale, Taylor's bundles and so on). Cards you've found are lit up, the rest are greyed out.

**Automatic detection.** The mod watches for Hypixel's own drop messages, like `RARE DROP!`, `CRAZY RARE DROP!`, `PRAY TO RNGESUS DROP!`, `PET DROP!`, `RARE CROP!` and the `RARE REWARD!` line when you claim a dungeon chest. It also looks at reward chest screens and at Croesus, so chest loot gets counted even when there's no chat line for it. It only counts drops while you're on Hypixel.

**Item details.** Click a card to open it. You get the item spinning in 3D on the left (using the item's real model), and on the right: the current market price, how to get it, its drop chance, and your own history with that item.

**Prices.** Bazaar items use the Bazaar insta-sell price straight from the Hypixel API. Auction items use the median of recent sales from Coflnet, falling back to the lowest BIN when there isn't enough sales data (it says which one you're looking at). To keep load off those APIs, prices are fetched once every two hours by a GitHub Action and the mod downloads that one file. If that's down, it asks the APIs directly. You can turn the shared feed off in Settings.

**Drop chances that follow the game.** Some chances change with the mayor, the SkyBlock calendar or events. The mod checks the current election and date and adjusts what it shows. Vincent's yearly dye picks are downloaded from this repository, so a new SkyBlock year doesn't need a mod update.

**History and stats.** Every drop is logged with the time, where you were (taken from the scoreboard) and what it was worth when it dropped. The History page lists everything, and the Stats page shows totals like the value of everything you've dropped and your average per drop. Items you've had many times are grouped so the list doesn't get out of hand. You can change that threshold in Settings.

**Search.** Press `/` or `Ctrl+F` inside the book to search every item by name.

**Notifications.** A chat line and a sound when something tracked drops, with its value. Both can be switched off.

## Requirements

| | |
|---|---|
| Minecraft | 26.2 |
| Mod loader | Fabric Loader 0.19.0 or newer |
| Java | 25 |
| Also needed | [Fabric API](https://modrinth.com/mod/fabric-api) and [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) |

There is no Forge or 1.8.9 version.

## Installing

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft 26.2 if you don't have it already.
2. Download `alldrops-<version>.jar` from the [releases page](https://github.com/BlazePack/alldrops/releases/latest).
3. Download Fabric API and Fabric Language Kotlin (links above) if they aren't in your mods folder yet.
4. Put all of them in your `.minecraft/mods` folder, or the mods folder of whatever launcher profile you use (Prism, Modrinth App, etc.).
5. Start the game, join Hypixel and type `/alldrops`.

To update, delete the old AllDrops jar and drop in the new one. Your progress is stored separately and carries over.

## Using it

| Command | What it does |
|---|---|
| `/alldrops` | Opens the book (`/raretrack` works too) |
| `/alldrops report` | Saves a bug report zip and gives you a link to open an issue |

Inside the book:

- **Left-click** a card to see its details. **Right-click** to mark it as found by hand (handy for drops you got before installing the mod).
- `Tab` and `Shift+Tab` move between tabs. Arrow keys, `PgUp`, `PgDn`, `Home` and `End` scroll.
- `S` changes the sort order, `Shift+S` goes back one, `R` reverses it, `M` shows only what you're missing.
- `/` or `Ctrl+F` to search, `Esc` to go back or close.
- On the History page, right-click an entry twice to delete it.

## Settings

Everything is in the Settings tab of the book:

- Turn drop tracking, notifications and sounds on or off
- Turn the 3D item models off if you'd rather have flat icons
- Choose whether to use the shared price feed or ask the APIs yourself
- Choose whether to download Vincent's dyes and drop-rate updates
- Refresh prices now
- Clear all progress and history (asks you to click twice)
- Export a bug report

## Where your data lives

Everything is in `.minecraft/config/alldrops/`:

- `progress.json` is what you've found, kept per SkyBlock profile
- `history.json` is the drop log
- `settings.json` is your settings
- `backups/` has a copy of the three files above from each of the last 7 days
- `remote/` caches the downloaded dye and price data
- `reports/` is where bug report zips go

If a file ever gets damaged, the mod keeps the broken copy next to it with `.corrupt` on the end instead of overwriting it, and you can restore from `backups/`.

## FAQ

**Can I get banned for this?**
AllDrops reads chat messages and chest screens and draws its own menu. It doesn't click anything, move you, send packets for you or automate anything. That's the same kind of thing most SkyBlock QoL mods do. Still, Hypixel's rules are Hypixel's, and any mod is used at your own risk.

**It didn't pick up a drop.**
Some drops don't have a chat message, or Hypixel changed the wording. Right-click the card to mark it by hand, and please open an issue with a bug report zip so it can be fixed.

**My old drops aren't in the book.**
The mod can only see drops that happen while it's installed. Right-click a card to mark something you already have.

**Does it work with Skyblocker, SkyHanni, Odin, Firmament...?**
It should. AllDrops doesn't change Hypixel's menus or hide chat messages. Apart from its own book and notifications, it only listens. If you find a mod it clashes with, open an issue.

**Why is a price missing or odd?**
Some items rarely sell, so there's not much data. Auction prices are the median of recent sales when there's enough data, and lowest BIN otherwise. The details page says which. Prices refresh every two hours.

**Does it send my data anywhere?**
No. It downloads public data (prices, the current mayor, Vincent's dyes) and that's all. Your progress and history stay on your computer. Bug reports are only created when you ask for one, and you choose whether to upload it.

**Will it work on other servers?**
No, detection only runs on Hypixel. There's a testing switch in Settings to turn that check off, but the chat formats are Hypixel's, so it won't do much elsewhere.

## Reporting bugs

1. Type `/alldrops report` in game, or use **Export bug report** in Settings. It saves a zip to `config/alldrops/reports/` and opens the folder.
2. Click the link it puts in chat (or go to [Issues](https://github.com/BlazePack/alldrops/issues/new/choose)) and pick **Bug report**.
3. Say what happened and what you expected, and attach the zip.

The zip contains your game and mod versions, the list of installed mods, your AllDrops settings and state, and only the AllDrops lines from your log. Nothing else from your chat or log goes into it, but feel free to open it and check before you upload.

For a drop that wasn't detected, a copy of the exact chat line helps a lot.

## Building from source

You need JDK 25.

```bash
git clone https://github.com/BlazePack/alldrops
cd alldrops
./gradlew build
```

The jar ends up in `build/libs/`. `./gradlew test` runs the tests for the parsing, sorting and save logic.

The item list in `data/drops/` is generated from the NEU repository by `scripts/catalog/build_catalog.py`, so edit the script rather than the JSON. [`docs/DATA_AND_PRICES.md`](docs/DATA_AND_PRICES.md) explains how the data and prices fit together, and [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) covers the code layout.

Every push to a branch builds a test jar, published as a pre-release named `dev-<branch>`. To make a real release, bump `mod_version` in `gradle.properties`, add a section for it to [`CHANGELOG.md`](CHANGELOG.md) and merge to `main`. The Release workflow builds the jar, tags the commit and publishes it with that changelog section as the notes.

## Credits

- Item data and drop tables come from the [NotEnoughUpdates repository](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO).
- Auction prices come from [Coflnet](https://sky.coflnet.com), Bazaar prices and election data from the [Hypixel API](https://api.hypixel.net).
- Dye sources and chances were checked against the [official Hypixel SkyBlock wiki](https://hypixelskyblock.minecraft.wiki).
- Chat formats were cross-checked against open-source mods like SkyHanni and Skyblocker. No code was copied from them.
- Item textures belong to Mojang and Hypixel.

AllDrops isn't affiliated with Hypixel or Mojang.

## License

[MIT](LICENSE)
