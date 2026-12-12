#!/usr/bin/env python3
"""
Downloads item icons for catalog entries that have no bundled icon yet, from Coflnet's
icon service (the rendered in-game texture for each SkyBlock item id), and normalises them
to 64x64 PNGs in src/client/resources/assets/alldrops/textures/icons/<id>.png.

    pip install pillow && python3 scripts/catalog/fetch_icons.py

Ids Coflnet has no icon for are listed at the end; the mod falls back to the item's vanilla
material (from item_meta.json) for those.
"""
import io, json, os, sys, time, urllib.request
from PIL import Image

ROOT = os.path.normpath(os.path.join(os.path.dirname(__file__), '..', '..'))
DATA = os.path.join(ROOT, 'data', 'drops')
ICONS = os.path.join(ROOT, 'src', 'client', 'resources', 'assets', 'alldrops', 'textures', 'icons')

def key(iid): return ''.join(c if c.isalnum() or c in '_.-' else '_' for c in iid.lower())

def tags(iid):
    """Coflnet uses Hypixel tags: pets are PET_<NAME>, runes RUNE_<NAME>, books ENCHANTMENT_<NAME>_<LVL>."""
    base, _, lvl = iid.partition(';')
    out = [iid, base]
    if lvl:
        out += [f'PET_{base}', f'RUNE_{base.removesuffix("_RUNE")}', f'ENCHANTMENT_{base}_{lvl}']
    return out

idx = json.load(open(os.path.join(DATA, 'index.json')))
ids = [e['id'] for c in idx['categories'] for e in json.load(open(os.path.join(DATA, c['file'])))['entries']]
todo = [i for i in ids if not os.path.isfile(os.path.join(ICONS, key(i) + '.png'))]
print(f'{len(todo)} icons to fetch')
failed = []
for iid in todo:
    ok = False
    for tag in tags(iid):
        try:
            req = urllib.request.Request(f'https://sky.coflnet.com/static/icon/{tag}', headers={'User-Agent': 'AllDrops catalog builder'})
            with urllib.request.urlopen(req, timeout=20) as r:
                img = Image.open(io.BytesIO(r.read())).convert('RGBA')
            if img.size != (64, 64):
                img = img.resize((64, 64), Image.NEAREST if img.width < 64 else Image.LANCZOS)
            img.save(os.path.join(ICONS, key(iid) + '.png'))
            ok = True
            break
        except Exception as e:
            last = e
        time.sleep(0.15)
    if not ok:
        failed.append(iid)
print(f'fetched {len(todo) - len(failed)}, no icon for {len(failed)}: {failed}')
