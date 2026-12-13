#!/usr/bin/env python3
"""
Regenerates data/drops/*.json from the NEU item repository plus the curated entries.

    git clone --depth 1 https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO /tmp/neu
    python3 scripts/catalog/build_catalog.py /tmp/neu

Data sources (nothing is made up):
  * constants/rngscore.json  - every RNG-meter drop per Catacombs floor (F1-F7, M1-M7) and per slayer boss
  * items/*.json "drops"     - mob drop tables with chances (sea creatures, pests, Diana, bosses, minibosses)
  * items/<ID>.json          - display name, rarity, lore, vanilla material, wiki link for each id
  * data/drops/*.json        - curated entries (chat aliases, detection, notes) kept and merged in
  * dye_sources.py           - dye groups and current drop chances from the official Hypixel SkyBlock Wiki
Rare = an RNG-meter drop, or a drop-table chance of 1% or less (common materials filtered out).
"""
import json, os, re, sys, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from dye_sources import DYES, DYE_GROUPS, DYE_NAMES

NEU = sys.argv[1]
ROOT = os.path.normpath(os.path.join(os.path.dirname(__file__), '..', '..'))
DATA = os.path.join(ROOT, 'data', 'drops')

RARITIES = ['VERY SPECIAL', 'SPECIAL', 'DIVINE', 'MYTHIC', 'LEGENDARY', 'EPIC', 'RARE', 'UNCOMMON', 'COMMON']
PET_TIERS = ['COMMON', 'UNCOMMON', 'RARE', 'EPIC', 'LEGENDARY', 'MYTHIC']
FLOOR_BOSS = {1: 'Bonzo', 2: 'Scarf', 3: 'The Professor', 4: 'Thorn', 5: 'Livid', 6: 'Sadan', 7: 'Necron'}

# Ids in the old hand-made catalog that do not exist in SkyBlock -> real id (None = drop entry).
RENAMED = {
    'PESTILENCE_RUNE;1': 'ZOMBIE_SLAYER_RUNE;1',
    'END_STONE_IDOL': 'ENDSTONE_IDOL',
    'GABAGOOL_DISTILLATE': 'CRUDE_GABAGOOL_DISTILLATE',
    'SEASONING': None,              # no such item ("Starfall Seasoning" is a drill part)
    'RAREFINDER_CHIP': 'RAREFINDER_GARDEN_CHIP',
    'PRINCES_CROWN_JEWEL': 'PRINCE_CROWN_JEWEL',
    'GHOSTLY_BOOTS': 'GHOST_BOOTS',
    'AUTOMATON_PARTS': None,        # not an item; Automatons drop individual parts
}

# Old curated entries that are not drops at all (checked on hypixelskyblock.minecraft.wiki, Dec 2026),
# so a rare-drop tracker can never see them drop. They are left out of the catalog.
NOT_DROPS = {
    'THE_ART_OF_WAR',      # bought from a merchant (listed as "Dungeon chests")
    'THE_ART_OF_PEACE',    # bought in the Regalia Room (listed as "Garden")
    'BOOK_OF_STATS',       # bought from a merchant (listed as "Dungeon chests")
    'JALAPENO_BOOK',       # crafted from Chili Peppers (listed as "Kuudra")
    'SINSEEKER_SCYTHE',    # crafted (Enderman Slayer 6 recipe), was filed under Revenant Horror
}

# Subgroup names used by earlier versions of this script (it re-reads its own output).
SUBGROUP_RENAMES = {'Glacite Mineshafts': 'Glacite Tunnels & Mineshafts'}

JUNK = re.compile(r'^(ENCHANTED_(?!BOOK_BUNDLE)|COMPACTED_|MUTANT_|FLAWED_|FINE_.*_GEM$|SKYBLOCK_COIN|GOLDEN_POWDER|'
                  r'WHIPPED_MAGMA_CREAM|LAPIS_CRYSTAL|TREASURITE|GLACITE_SHARD|REFINED_UMBER|OPAL_CRYSTAL|LOTUS_SILVER|'
                  r'LOTUS_GOLD|POLISHED_PUMPKIN|PUMPKIN_GUTS|EDIBLE_SEAWEED|VEILSHROOM_BUNCH|WATER_HYACINTH|SIGNAL_ENHANCER|'
                  r'CARNIVAL_TICKET|CONDENSED_WATER_LILY|GENERATOR_UPGRADE|HELIXIS|SEA_BRINE|FLAMES$|BEATING_HEART|PREMIUM_FLESH|'
                  r'WRIGGLING_LARVA|SALMON_OPAL|SNOW_SUIT_|PRESENTS$|BIG_XTREE|NUTCRACKER$|PARTY_GLOVES|PARTY_CLOAK|SNOWMAN_MASK|'
                  r'SNOW_GENERATOR|BATTLE_DISC|WINTER_DISC)')

def strip(s): return re.sub('§.', '', s or '').strip()

ROMAN = ['', 'I', 'II', 'III', 'IV', 'V', 'VI', 'VII', 'VIII', 'IX', 'X']

items = {}
def item(iid):
    if iid not in items:
        p = os.path.join(NEU, 'items', iid + '.json')
        items[iid] = json.load(open(p)) if os.path.isfile(p) else None
    return items[iid]

def rarity_of(d, iid):
    if ';' in iid and d and strip(d.get('lore', [''])[-1]).endswith('PET'):
        t = int(iid.split(';')[1]); return PET_TIERS[t] if t < len(PET_TIERS) else 'UNKNOWN'
    for line in reversed((d or {}).get('lore', [])):
        s = strip(line).upper()
        for r in RARITIES:
            if s.startswith(r): return r.replace(' ', '_')
    return 'UNKNOWN'

def is_book(d): return d and d.get('itemid') == 'minecraft:enchanted_book'
def is_pet(d, iid): return ';' in iid and d and strip(d['lore'][-1]).endswith('PET')

def name_of(d, iid):
    if is_book(d):
        base, lvl = iid.split(';') if ';' in iid else (iid, '0')
        base = re.sub('_NEW$', '', base)
        words = base.replace('_', ' ').title()
        return f"{words} {ROMAN[int(lvl)] if int(lvl) < len(ROMAN) else lvl} Book".replace('  ', ' ')
    n = strip(d['displayname']) if d else iid.replace('_', ' ').title()
    n = re.sub(r'^\[Lvl \{LVL\}\]\s*', '', n).lstrip('◆ ').strip()
    if is_pet(d, iid): n = f"{n} Pet"
    return n

def chat_aliases(d, iid, name):
    out = []
    if is_book(d): out.append(f"Enchanted Book ({name.removesuffix(' Book')})")
    if is_pet(d, iid): out.append(name.removesuffix(' Pet'))
    disp = strip(d['displayname']) if d else ''
    if disp and disp != name and not is_book(d) and '{LVL}' not in disp: out.append(disp.lstrip('◆ ').strip())
    return out

def pct(c):
    m = re.match(r'\s*([\d.]+)\s*%', c or '')
    return float(m.group(1)) if m else None

# ---------- collect generated facts ----------
entries = {}   # id -> dict(category, subgroup, sources(list), detect, oneIn)
def add(iid, category, subgroup, source, detect, chance=None, prefer=False):
    e = entries.get(iid)
    if e is None or prefer:
        old = e['sources'] if e else []
        e = entries[iid] = dict(category=category, subgroup=subgroup, sources=old, detect=detect, best=None)
    if source and source not in e['sources']: e['sources'].append(source)
    if chance and (e['best'] is None or chance > e['best']): e['best'] = chance

rng = json.load(open(os.path.join(NEU, 'constants', 'rngscore.json')))

# Dungeons: floor-specific vs shared (on 2+ different floor numbers)
floors = collections.defaultdict(set)
for fl, drops in rng['catacombs'].items():
    for iid in drops: floors[iid].add(fl)
for iid, fls in floors.items():
    nums = sorted({int(f[1]) for f in fls})
    label = ', '.join(sorted(fls, key=lambda f: (int(f[1]), f[0] == 'M')))
    if iid.startswith('DYE_'):
        continue  # dyes live in the Dyes tab; source recorded below
    sg = 'Shared Floor Loot' if len(nums) > 1 else f"Floor {nums[0]} · {FLOOR_BOSS[nums[0]]}"
    add(iid, 'dungeons', sg, f"Catacombs chests: {label}", 'chest')

# Slayers (RNG meter)
for boss, drops in rng['slayer'].items():
    for iid in drops:
        if iid.startswith('DYE_'): continue
        if iid in entries and entries[iid]['category'] == 'slayers' and entries[iid]['subgroup'] != boss:
            entries[iid]['subgroup'] = 'Shared Slayer Loot'
            add(iid, 'slayers', 'Shared Slayer Loot', boss, 'magic_find'); continue
        add(iid, 'slayers', boss, boss, 'magic_find')

# Drop tables
def classify(mob, rec):
    pan = rec.get('panorama') or ''
    extra = ' '.join(strip(x) for x in rec.get('extra', []))
    n = mob.lower()
    if rec.get('fishing_xp') or mob.endswith('_SC'):
        if 'lava' in extra.lower(): return 'fishing', 'Lava Sea Creatures'
        if pan in ('winter', 'dynamic'): return 'fishing', 'Event Sea Creatures'
        return 'fishing', 'Water Sea Creatures'
    if pan == 'garden': return 'farming', 'Pests'
    if pan == 'dungeon':
        name = strip(rec.get('name'))
        for k, b in FLOOR_BOSS.items():
            if name.startswith(b): return 'dungeons', f"Floor {k} · {b}"
        return 'dungeons', 'Shared Floor Loot'
    if re.search(r'MINOS|GAIA|HARPY|CRETAN|MANTICORE|SPHINX|LYNX|NYMPH|MINOTAUR', mob): return 'diana', 'Mythological Creatures'
    if re.search(r'REVENANT_HORROR|TARANTULA_BROOD|SVEN_PACK|VOIDGLOOM|INFERNO_DEMON|RIFTSTALKER', mob): return None, None
    if pan == 'mineshaft' or mob.startswith('GLACITE_WALKER'): return 'mining', 'Glacite Tunnels & Mineshafts'
    if mob.startswith('SHINY_PIG'): return 'events', 'Year of the Pig'
    if 'TREE_GIFTS' in mob: return 'foraging', 'Tree Gifts'
    if pan == 'crystal_hollows': return 'mining', 'Crystal Hollows'
    if pan in ('mining_3', 'mining_2', 'mining_1'): return 'mining', 'Dwarven Mines & Deep Caverns'
    if n.endswith('_gift') or n.endswith('_gifts') and 'tree' not in n: return 'events', 'Gifts'
    if pan.startswith('foraging'): return 'combat', 'Foraging Islands'
    if pan == 'crimson_isle': return 'combat', 'Crimson Isle'
    if pan == 'combat_3': return 'combat', 'The End & Dragons'
    if pan == 'rift': return 'combat', 'The Rift'
    if pan == 'lotus_atoll': return 'combat', 'Foraging Islands'
    return 'combat', 'Hub & Spider\'s Den'

common = collections.defaultdict(list)   # id -> [(category, subgroup, source)] for drops above 1%
for f in sorted(os.listdir(os.path.join(NEU, 'items'))):
    d = json.load(open(os.path.join(NEU, 'items', f)))
    for rec in d.get('recipes') or []:
        if rec.get('type') != 'drops': continue
        mob = d['internalname']
        cat, sg = classify(mob, rec)
        mobname = strip(rec.get('name'))
        for dr in rec.get('drops', []):
            iid = dr['id'].split(':')[0]
            p = pct(dr.get('chance'))
            if p is not None and p > 1.0 and cat and not JUNK.match(iid):
                common[iid].append((cat, sg, f"{mobname} ({dr['chance'].strip()})"))
            if p is None or p > 1.0 or JUNK.match(iid): continue
            dd = item(iid)
            # Common-rarity table drops (boosters, basic materials) are not rare; pets and books stay.
            if dd and rarity_of(dd, iid) == 'COMMON' and not is_pet(dd, iid) and not is_book(dd): continue
            src = f"{mobname} ({dr['chance'].strip()})"
            if iid.startswith('DYE_'):
                add(iid, 'dyes', 'Drop Dyes', src, 'dye_wow', p); continue
            if cat is None:   # slayer boss tables: only add the chance to an existing slayer entry
                if iid in entries: add(iid, entries[iid]['category'], entries[iid]['subgroup'], None, entries[iid]['detect'], p)
                continue
            if iid in entries:
                add(iid, entries[iid]['category'], entries[iid]['subgroup'], src, entries[iid]['detect'], p)
            else:
                add(iid, cat, sg, src, 'pet_drop' if ';' in iid and is_pet(item(iid), iid) else 'magic_find', p)

# Dyes from RNG meters (slayer / dungeon) that are not in drop tables
for boss, drops in rng['slayer'].items():
    for iid in drops:
        if iid.startswith('DYE_'): add(iid, 'dyes', 'Drop Dyes', f"{boss} (RNG meter)", 'dye_wow')
for fl, drops in rng['catacombs'].items():
    for iid in drops:
        if iid.startswith('DYE_'): add(iid, 'dyes', 'Drop Dyes', f"Catacombs {fl} chests", 'dye_wow')

# ---------- merge curated entries ----------
idx = json.load(open(os.path.join(DATA, 'index.json')))
curated = {}
for c in idx['categories']:
    for e in json.load(open(os.path.join(DATA, c['file'])))['entries']:
        iid = RENAMED.get(e['id'], e['id'])
        if iid is None or iid in NOT_DROPS: continue
        curated[iid] = e

CURATED_CATEGORY = {  # where curated-only entries go in the new layout
    'Armor Set Crops': ('farming', 'Rare Crops & Garden'), 'Garden Misc': ('farming', 'Rare Crops & Garden'),
    'Pests': ('farming', 'Pests'),
    'Crystal Hollows Ghosts': ('mining', 'Dwarven Mines & Deep Caverns'), 'Crystal Hollows': ('mining', 'Crystal Hollows'),
    'Mining Rares': ('mining', 'Crystal Hollows'), 'Mineshaft Keys': ('mining', 'Glacite Tunnels & Mineshafts'),
    'Recombobulators': ('dungeons', 'Shared Floor Loot'), 'Potato Books': ('dungeons', 'Shared Floor Loot'),
    'Attribute Books': ('misc', 'Books & Upgrades'), 'Dungeon Fragments': ('dungeons', 'Floor 6 · Sadan'),
    'Wither Scrolls': ('dungeons', 'Floor 7 · Necron'), 'Master Stars': ('dungeons', 'Shared Floor Loot'),
    'Mythological Ritual': ('diana', 'Mythological Creatures'), 'Minotaur': ('diana', 'Mythological Creatures'),
    'Enchanted Books': ('diana', 'Mythological Creatures'),
}
for iid, e in curated.items():
    if iid.startswith('DYE_') or iid.endswith('_DYE'):
        add(iid, 'dyes', 'Drop Dyes' if iid in entries else 'Other Dyes', None, e.get('detect', 'dye_wow'))
        for s in e.get('sources', []):
            if iid not in entries or not entries[iid]['sources']: add(iid, 'dyes', entries[iid]['subgroup'], s, entries[iid]['detect'])
        continue
    if iid in entries: continue
    if iid in common:
        # Not rare enough for the 1% cut, but a hand-picked entry: use the real drop table instead of the
        # old hand-written source text (e.g. Corleonite is dropped by Boss Corleone, not "Mineshafts").
        cat, sg, _ = common[iid][0]
        add(iid, cat, sg, None, e.get('detect', 'magic_find'))
        entries[iid]['sources'] = [src for c, s, src in common[iid] if (c, s) == (cat, sg)]
        entries[iid]['best'] = max(pct(src.rsplit('(', 1)[1]) for src in entries[iid]['sources'])
        continue
    cat = e['category']
    if cat in ('slayers',): sg = e['subgroup']
    elif cat == 'dungeons':
        m = re.search(r'(\d)', e['subgroup'])
        sg = f"Floor {m.group(1)} · {FLOOR_BOSS[int(m.group(1))]}" if m else 'Shared Floor Loot'
    elif e['subgroup'] in CURATED_CATEGORY: cat, sg = CURATED_CATEGORY[e['subgroup']]
    elif cat == 'fishing':
        # Already in the generated layout (this script reads its own previous output): keep it, so
        # re-running is idempotent. Older curated names: anything "Winter" is an event creature.
        if e['subgroup'] in ('Water Sea Creatures', 'Lava Sea Creatures', 'Event Sea Creatures'): sg = e['subgroup']
        else: sg = 'Water Sea Creatures' if 'Winter' not in e['subgroup'] else 'Event Sea Creatures'
    else: sg = SUBGROUP_RENAMES.get(e['subgroup'], e['subgroup'])
    add(iid, cat, sg, None, e.get('detect', 'magic_find'))
    entries[iid]['sources'] = list(e.get('sources', []))

# Master stars: the floor they come from (from the RNG meter data above) is clearer as a floor-specific entry.
for iid in ('FIRST_MASTER_STAR', 'SECOND_MASTER_STAR', 'THIRD_MASTER_STAR', 'FOURTH_MASTER_STAR', 'FIFTH_MASTER_STAR'):
    if iid in entries: entries[iid]['subgroup'] = 'Master Stars & Skulls'
for iid in list(entries):
    if iid.startswith('MASTER_SKULL_TIER_'): entries[iid]['subgroup'] = 'Master Stars & Skulls'

# Dyes: group by how they are obtained, with the wiki's current chances (see dye_sources.py).
dye_per = {}
for iid, (group, wiki, per) in DYES.items():
    if iid not in entries:
        add(iid, 'dyes', group, None, 'dye_wow')
    e = entries[iid]
    e['category'], e['subgroup'] = 'dyes', group
    if wiki is not None:
        meter = [s for s in e['sources'] if s.endswith('(RNG meter)') or (s.startswith('Catacombs ') and s.endswith(' chests'))]
        e['sources'] = list(wiki) + meter
    if per is None: e['detect'] = 'manual'   # bought or won, never announced as a drop
    chances = [pct(s.rsplit('(', 1)[1]) for s in e['sources'] if '(' in s and '%' in s.rsplit('(', 1)[1]]
    e['best'] = max(chances) if chances else None
    dye_per[iid] = per
missing_dyes = sorted(i for i, g in entries.items() if g['category'] == 'dyes' and i not in DYES)
if missing_dyes: print('WARNING: dyes not in dye_sources.py (add them from the wiki):', missing_dyes)

# ---------- write ----------
CATS = [
    ('slayers', 'Slayers', 'Rare drops and RNG-meter rewards from every Slayer boss.'),
    ('dungeons', 'Dungeons', 'Catacombs F1-F7 and Master Mode chest loot, sorted by floor; loot found on several floors is listed once under Shared.'),
    ('dyes', 'Dyes', 'Every custom dye, grouped by how you get it: slayers, combat, dungeons, fishing, mining, farming, events, shops and animated dyes.'),
    ('fishing', 'Fishing', 'Rare sea creature drops (water, lava and event creatures).'),
    ('mining', 'Mining', 'Dwarven Mines, Crystal Hollows and Glacite Mineshaft rare drops.'),
    ('farming', 'Farming', 'Garden pests and rare crops.'),
    ('foraging', 'Foraging', 'Rare rewards from Galatea Tree Gifts.'),
    ('diana', 'Diana', 'Mythological Ritual creature drops.'),
    ('combat', 'Bosses & Combat', 'Rare drops from bosses, minibosses and mobs across the islands.'),
    ('events', 'Events', 'Seasonal gift rewards and Year of the Pig drops.'),
    ('misc', 'Other', 'Other rare items.'),
]
SUB_ORDER = {
    'slayers': list(rng['slayer'].keys()) + ['Shared Slayer Loot'],
    'dungeons': ['Shared Floor Loot', 'Master Stars & Skulls'] + [f"Floor {k} · {b}" for k, b in FLOOR_BOSS.items()],
    'dyes': DYE_GROUPS,
    'events': ['Gifts', 'Year of the Pig'],
    'fishing': ['Water Sea Creatures', 'Lava Sea Creatures', 'Event Sea Creatures'],
    'mining': ['Dwarven Mines & Deep Caverns', 'Crystal Hollows', 'Glacite Tunnels & Mineshafts'],
    'farming': ['Pests', 'Rare Crops & Garden'],
}
RANK = {r: i for i, r in enumerate(['UNKNOWN', 'COMMON', 'UNCOMMON', 'RARE', 'EPIC', 'LEGENDARY', 'MYTHIC', 'DIVINE', 'SPECIAL', 'VERY_SPECIAL'])}

def render_info(d):
    """What the 3D item view needs: the modern item model, a player-head skin, leather dye colour, glint."""
    nbt = d.get('nbttag', '')
    model = re.search(r'ItemModel:"([^"]+)"', nbt)
    skull = re.search(r'Value:"([A-Za-z0-9+/=]+)"', nbt)
    color = re.search(r'display:\{[^}]*?color:(\d+)', nbt)
    glint = re.search(r'ench:\[[^\]]', nbt)
    return dict(model=model.group(1) if model else None, skull=skull.group(1) if skull else None,
                color=int(color.group(1)) if color else None, glint=True if glint else None)


meta, odds, missing = {}, {}, []
by_cat = collections.defaultdict(list)
for iid, g in entries.items():
    d = item(iid)
    if d is None:
        missing.append(iid); continue
    name = name_of(d, iid)
    cur = curated.get(iid, {})
    if cur.get('name') and not is_book(d) and not is_pet(d, iid): name = strip(d['displayname']).lstrip('◆ ').strip() or cur['name']
    extra_alias = []
    if iid in DYE_NAMES: name, old = DYE_NAMES[iid]; extra_alias = [old]
    aliases = sorted(set(cur.get('chatAliases', []) + chat_aliases(d, iid, name) + extra_alias) - {name})
    e = dict(id=iid, name=name, category=g['category'], subgroup=g['subgroup'], rarity=rarity_of(d, iid),
             sources=g['sources'] or ['Source not listed in NEU data'], detect=g['detect'])
    if aliases: e['chatAliases'] = aliases
    if cur.get('notes'): e['notes'] = cur['notes']
    by_cat[g['category']].append(e)
    lore = [l for l in d.get('lore', [])]
    meta[iid] = {k: v for k, v in dict(lore=lore, material=d.get('itemid'), damage=d.get('damage', 0),
                                     wiki=(d.get('info') or [None])[0], **render_info(d)).items() if v not in (None, [], '')}
    if g['best']:
        per = dye_per.get(iid) or ('kill' if g['detect'] != 'chest' else 'run')
        odds[iid] = {'oneIn': max(1, round(100 / g['best'])), 'per': per}

legacy = {k: v for k, v in RENAMED.items() if v}
new_index = dict(version=2, name='AllDrops Catalog', generatedFrom='NotEnoughUpdates-REPO (rngscore + drop tables) + curated entries',
                 renamedIds=legacy, categories=[])
for cid, label, desc in CATS:
    lst = by_cat.get(cid, [])
    if not lst: continue
    order = SUB_ORDER.get(cid, [])
    lst.sort(key=lambda e: (order.index(e['subgroup']) if e['subgroup'] in order else len(order), e['subgroup'],
                            -RANK.get(e['rarity'], 0), e['name']))
    json.dump(dict(category=cid, label=label, description=desc, entries=lst),
              open(os.path.join(DATA, f'{cid}.json'), 'w'), indent=2, ensure_ascii=False)
    new_index['categories'].append(dict(id=cid, file=f'{cid}.json', label=label))
json.dump(new_index, open(os.path.join(DATA, 'index.json'), 'w'), indent=2, ensure_ascii=False)
json.dump(meta, open(os.path.join(DATA, 'item_meta.json'), 'w'), ensure_ascii=False, separators=(',', ':'), sort_keys=True)
old_odds = json.load(open(os.path.join(DATA, 'odds.json')))
merged = {RENAMED.get(k, k): v for k, v in old_odds.get('odds', {}).items() if RENAMED.get(k, k)}
merged = {k: v for k, v in merged.items() if k not in DYES}   # dye odds always come from dye_sources.py
merged.update(odds)
old_odds['odds'] = {k: v for k, v in sorted(merged.items()) if k in entries}
json.dump(old_odds, open(os.path.join(DATA, 'odds.json'), 'w'), indent=2, ensure_ascii=False)
for cid, *_ in CATS:
    if cid not in by_cat and os.path.isfile(os.path.join(DATA, f'{cid}.json')):
        os.remove(os.path.join(DATA, f'{cid}.json'))
print('entries', sum(len(v) for v in by_cat.values()), {k: len(v) for k, v in by_cat.items()}, 'missing in NEU:', missing)

# RNG meter requirements (score needed to guarantee the selected drop), per meter.
rng_out = collections.defaultdict(list)
for fl, drops in rng['catacombs'].items():
    for iid, score in drops.items():
        rng_out[iid].append(dict(meter=fl, score=score))
for boss, drops in rng['slayer'].items():
    for iid, score in drops.items():
        rng_out[iid].append(dict(meter=boss, score=score))
known = set()
for f in os.listdir(DATA):
    if f.endswith('.json') and f not in ('index.json', 'item_meta.json', 'odds.json', 'schema.json', 'rng_meter.json', 'modifiers.json'):
        known.update(e['id'] for e in json.load(open(os.path.join(DATA, f)))['entries'])
rng_out = {k: sorted(v, key=lambda m: (m['meter'][0] not in 'FM', m['meter'])) for k, v in sorted(rng_out.items()) if k in known}
json.dump(dict(version=1, source='NEU-REPO constants/rngscore.json', meters=rng_out),
          open(os.path.join(DATA, 'rng_meter.json'), 'w'), indent=1, ensure_ascii=False)
print('rng_meter.json:', len(rng_out), 'items')
