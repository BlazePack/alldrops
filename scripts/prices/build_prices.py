#!/usr/bin/env python3
"""
Builds the shared price file every AllDrops player downloads (see docs/PRICES.md).

Run by .github/workflows/prices.yml every 2 hours. It makes the same requests the mod used to
make on every player's computer, once, and writes one JSON file:

- Hypixel Bazaar (/v2/skyblock/bazaar): insta-sell price, insta-buy as fallback.
- Coflnet lowest BIN for every auction item (/api/prices/neu), one request.
- Coflnet median of recent sales per auction item (/api/item/price/<tag>).

Ids are mapped exactly like core/PriceIds.kt. No price is ever invented: an item the
markets don't know is simply left out.

Usage: build_prices.py <repo root> <output file>
"""
import json
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

UA = "AllDrops-price-feed (+https://github.com/BlazePack/alldrops)"
PET_TIERS = ["COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"]
SALES_DELAY = 0.5


def get_json(url, timeout=30):
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "application/json"})
    with urllib.request.urlopen(req, timeout=timeout) as res:
        return json.loads(res.read().decode("utf-8"))


def positive(v):
    try:
        f = float(v)
    except (TypeError, ValueError):
        return None
    return f if f > 0 and f != float("inf") else None


def bazaar_candidates(item_id, is_book):
    base, _, level = item_id.partition(";")
    out = []
    if is_book and level:
        out.append(f"ENCHANTMENT_{base}_{level}")
    out.append(item_id)
    if level:
        out.append(base)
    return list(dict.fromkeys(out))


def coflnet_sales_query(item_id, is_pet):
    if ";" not in item_id:
        return item_id
    if not is_pet:
        return None
    base, _, level = item_id.partition(";")
    try:
        tier = PET_TIERS[int(level)]
    except (ValueError, IndexError):
        return None
    return f"PET_{base}?Rarity={tier}"


def load_catalog(root):
    drops = root / "data" / "drops"
    index = json.loads((drops / "index.json").read_text("utf-8"))
    meta = json.loads((drops / "item_meta.json").read_text("utf-8"))
    entries = []
    for cat in index.get("categories", []):
        data = json.loads((drops / cat["file"]).read_text("utf-8"))
        entries.extend(e for e in data.get("entries", []) if e.get("id"))
    return entries, meta


def main():
    root, out = Path(sys.argv[1]), Path(sys.argv[2])
    entries, meta = load_catalog(root)
    ids = list(dict.fromkeys(e["id"] for e in entries))
    detect = {e["id"]: e.get("detect", "") for e in entries}

    def is_book(i):
        return (meta.get(i) or {}).get("material") == "minecraft:enchanted_book"

    def is_pet(i):
        lore = (meta.get(i) or {}).get("lore") or []
        return detect.get(i) == "pet_drop" or (bool(lore) and str(lore[-1]).endswith("PET"))

    quotes = {}
    problems = []

    # Bazaar
    bazaar_at = 0
    try:
        bz = get_json("https://api.hypixel.net/v2/skyblock/bazaar")
        if not bz.get("success"):
            raise RuntimeError(bz.get("cause") or "success=false")
        products = bz.get("products") or {}
        bazaar_at = int(time.time() * 1000)
        for i in ids:
            prod = next((products[c] for c in bazaar_candidates(i, is_book(i)) if c in products), None)
            if not prod:
                continue
            qs = prod.get("quick_status") or {}
            sell, buy = positive(qs.get("sellPrice")), positive(qs.get("buyPrice"))
            value = sell or buy
            if value:
                quotes[i] = {"value": value, "source": "BAZAAR", "updatedAt": bazaar_at, "instaBuy": buy, "instaSell": sell}
    except Exception as e:  # keep going: auction prices are still useful
        problems.append(f"Bazaar: {e}")

    # Lowest BIN
    auction_at = 0
    try:
        lbins = get_json("https://sky.coflnet.com/api/prices/neu", 60)
        auction_at = int(time.time() * 1000)
        for i in ids:
            if quotes.get(i, {}).get("source") == "BAZAAR":
                continue
            lbin = positive(lbins.get(i))
            if lbin:
                quotes[i] = {"value": lbin, "source": "LOWEST_BIN", "updatedAt": auction_at, "lowestBin": lbin}
    except Exception as e:
        problems.append(f"Lowest BIN: {e}")

    # Recent sales medians
    sales_ok = sales_err = 0
    for i in ids:
        if quotes.get(i, {}).get("source") == "BAZAAR":
            continue
        q = coflnet_sales_query(i, is_pet(i))
        if q is None:
            continue
        for attempt in range(2):
            try:
                obj = get_json(f"https://sky.coflnet.com/api/item/price/{q}", 15)
                median, volume = positive(obj.get("median")), positive(obj.get("volume"))
                if median and volume:
                    prev = quotes.get(i, {})
                    quotes[i] = {
                        "value": median, "source": "AUCTION_SALES", "updatedAt": int(time.time() * 1000),
                        "lowestBin": prev.get("lowestBin"), "salesMin": positive(obj.get("min")),
                        "salesMax": positive(obj.get("max")), "salesVolume": volume,
                    }
                    sales_ok += 1
                break
            except urllib.error.HTTPError as e:
                if e.code == 429 and attempt == 0:
                    time.sleep(30)
                    continue
                if e.code not in (400, 404):
                    sales_err += 1
                break
            except Exception:
                sales_err += 1
                break
        time.sleep(SALES_DELAY)
    if sales_err:
        problems.append(f"Auction sales: {sales_err} requests failed")

    if not quotes:
        print("No prices at all; not publishing.", problems, file=sys.stderr)
        sys.exit(1)

    for q in quotes.values():
        for k in [k for k, v in q.items() if v is None]:
            del q[k]
    doc = {
        "version": 1,
        "generatedAt": int(time.time() * 1000),
        "bazaarAt": bazaar_at,
        "auctionAt": auction_at,
        "problems": problems,
        "quotes": dict(sorted(quotes.items())),
    }
    out.write_text(json.dumps(doc, separators=(",", ":")), "utf-8")
    by_source = {}
    for q in quotes.values():
        by_source[q["source"]] = by_source.get(q["source"], 0) + 1
    print(f"Wrote {len(quotes)} prices of {len(ids)} items {by_source}; sales ok {sales_ok}; problems {problems}")


if __name__ == "__main__":
    main()
