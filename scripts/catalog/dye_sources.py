"""
Dye groups and sources, taken from the official Hypixel SkyBlock Wiki "Dyes" page
(https://hypixelskyblock.minecraft.wiki/w/Dyes, read 2026-12-13, after the 0.27.3 Magic Find
rework rate changes and the Copper -> Brass rename). Nothing here is guessed: every line below
is a row of that page's "Obtaining" column, rewritten as "<source> (<chance>)" so the mod can
show it and work out odds.

Dyes are grouped by HOW they are obtained. Groups that would hold only one or two dyes are
merged into "Other Dyes".

sources = None keeps the per-mob list from the NEU drop tables, used where the wiki only says
"by sea creature rarity" or "any skeleton" and the NEU per-mob chances match the wiki's.
"""

# Display order of the dye subgroups in the Dyes tab.
DYE_GROUPS = [
    'Slayer Drops', 'Combat Drops', 'Dungeon Drops', 'Fishing Drops', 'Mining Drops', 'Farming Drops',
    'Foraging & Hunting', 'Event Drops', 'Shops & Auctions', 'Fire Sale Dyes', "Taylor's Seasonal Bundles",
    'Other Dyes',
]


def _tiers(boss, chances):
    roman = ['I', 'II', 'III', 'IV', 'V']
    return [f"{boss} {roman[i]} ({c}%)" for i, c in enumerate(chances)]


def _each(mobs, chance):
    return [f"{m} ({chance}%)" for m in mobs]


SLAYER_RATES = ['0.00004', '0.0001', '0.0002', '0.0004', '0.001']

# id -> (group, sources or None, odds "per" word)
DYES = {
    # ---- Slayer bosses ----
    'DYE_MATCHA': ('Slayer Drops', _tiers('Revenant Horror', SLAYER_RATES), 'kill'),
    'DYE_BRICK_RED': ('Slayer Drops', _tiers('Tarantula Broodfather', SLAYER_RATES), 'kill'),
    'DYE_CELESTE': ('Slayer Drops', _tiers('Sven Packmaster', SLAYER_RATES[:4]), 'kill'),
    'DYE_BYZANTIUM': ('Slayer Drops', _tiers('Voidgloom Seraph', SLAYER_RATES[:4]), 'kill'),
    'DYE_FLAME': ('Slayer Drops', _tiers('Inferno Demonlord', SLAYER_RATES[:4]), 'kill'),
    'DYE_SANGRIA': ('Slayer Drops', _tiers('Riftstalker Bloodfiend', ['0.004', '0.005', '0.00667', '0.01', '0.02']), 'kill'),

    # ---- Regular combat: island mobs, bosses, Kuudra ----
    'DYE_BONE': ('Combat Drops', None, 'kill'),   # any Skeleton, 0.0000333%
    'DYE_CYCLAMEN': ('Combat Drops',
                     _each(['Blaze', 'Flaming Spider', 'Flare', 'Kada Knight', 'Magma Cube', 'Magma Cube Rider',
                            'Mushroom Bull', 'Wither Skeleton', 'Wither Spectre'], '0.00001')
                     + _each(['Ashfang Acolyte', 'Ashfang Follower', 'Ashfang Underling', 'Ghast', 'Magma Glare',
                              'Millennia-Aged Blaze', 'Smoldering Blaze', 'Unstable Magma', 'Wither Guard'], '0.00004')
                     + _each(['Ashfang', 'Barbarian Duke X', 'Bladesoul', 'Hellwisp', 'Mage Outlaw', 'Magma Boss',
                              'Matcho', 'Vanquisher'], '0.0004'), 'kill'),
    'DYE_PEARLESCENT': ('Combat Drops',
                        _each(['Enderman', 'Endermite', 'Obsidian Defender', 'Seer', 'Zealot', 'Zealot Bruiser'], '0.00001')
                        + _each(['Nest Endermite', 'Voidling Extremist', 'Voidling Fanatic'], '0.00002')
                        + _each(['End Stone Protector', 'Old Dragon', 'Protector Dragon', 'Strong Dragon',
                                 'Unstable Dragon', 'Wise Dragon', 'Young Dragon', 'Special Zealot'], '0.001')
                        + ['Superior Dragon (0.004%)'], 'kill'),
    'DYE_PERIWINKLE': ('Combat Drops', ['Runic mob, Lv 1-49 (0.00025%)', 'Runic mob, Lv 50-99 (0.0005%)',
                                        'Runic mob, Lv 100-149 (0.001%)', 'Runic mob, Lv 150-199 (0.002%)',
                                        'Runic mob, Lv 200+ (0.004%)'], 'kill'),
    'DYE_CELADON': ('Combat Drops', ['Bacte (0.1%)', 'Blobbercyst (0.01%)', 'Leech Alpha (0.02%)',
                                     'Leech Swarm (0.004%)', 'Leech Supreme (0.04%)'], 'kill'),
    'TENTACLE_DYE': ('Combat Drops', ['Kuudra Basic paid chest (0.002%)', 'Kuudra Hot paid chest (0.0025%)',
                                      'Kuudra Burning paid chest (0.00333%)', 'Kuudra Fiery paid chest (0.005%)',
                                      'Kuudra Infernal paid chest (0.01%)'], 'run'),

    # ---- Dungeons ----
    'DYE_LIVID': ('Dungeon Drops', ['Master Mode Floor 5 Bedrock Chest (0.02%)'], 'run'),
    'DYE_NECRON': ('Dungeon Drops', ['Master Mode Floor 7 Bedrock Chest (0.04%)'], 'run'),
    'DYE_SECRET': ('Dungeon Drops', ['Bonus drop from finding a Dungeon Secret (0.0004%)'], 'secret'),

    # ---- Fishing ----
    'DYE_AQUAMARINE': ('Fishing Drops', None, 'kill'),   # aquatic sea creatures, by rarity
    'DYE_CARMINE': ('Fishing Drops', None, 'kill'),      # magmatic (lava) sea creatures, by rarity
    'DYE_ICEBERG': ('Fishing Drops', None, 'kill'),      # frozen sea creatures, by rarity
    'DYE_TREASURE': ('Fishing Drops', ['GOOD CATCH (0.0001%)', 'GREAT CATCH (0.001%)', 'OUTSTANDING CATCH (0.01%)'], 'catch'),

    # ---- Mining ----
    'DYE_FROSTBITTEN': ('Mining Drops', ['Lapis Corpse (0.0004%)', 'Umber Corpse (0.004%)', 'Tungsten Corpse (0.004%)',
                                         'Vanguard Corpse (0.01%)'], 'corpse'),
    'DYE_JADE': ('Mining Drops', ['Crystal Nucleus run (0.001%)'], 'run'),
    'DYE_NYANZA': ('Mining Drops', ['Completing a Commission (0.001%)'], 'commission'),
    'DYE_FOSSIL': ('Mining Drops', ['Excavating a Suspicious Scrap (0.0004%)'], 'excavation'),

    # ---- Farming / Garden ----
    'DYE_DUNG': ('Farming Drops', None, 'kill'),         # vacuumed pests; Field Mouse / Lunar Moth 0.002%
    'DYE_COPPER': ('Farming Drops', ['Uncommon Garden Visitor (0.001%)', 'Rare Garden Visitor (0.002%)',
                                     'Legendary Garden Visitor (0.004%)', 'Mythic Garden Visitor (0.02%)',
                                     'Special Garden Visitor (0.2%)'], 'visitor'),
    'DYE_WILD_STRAWBERRY': ('Farming Drops', ['Breaking crops (0.000000667%)',
                                              "Vincent's Garden visitor offer (0.04%)"], 'visitor'),

    # ---- Foraging & Hunting ----
    'DYE_MANGO': ('Foraging & Hunting', None, 'gift'),   # Galatea Tree Gifts
    'DYE_EMERALD': ('Foraging & Hunting', ['Common Critter, Critter Safari (0.0002%)', 'Uncommon Critter, Critter Safari (0.0004%)',
                                           'Rare Critter, Critter Safari (0.001%)', 'Epic Critter, Critter Safari (0.002%)',
                                           'Legendary Critter, Critter Safari (0.004%)',
                                           'Sparkling Critters: 100x more likely'], 'catch'),
    'DYE_PELT': ('Foraging & Hunting', ['Trackable Trapper animal (0.002%)', 'Untrackable Trapper animal (0.004%)',
                                        'Undetected Trapper animal (0.01%)', 'Endangered Trapper animal (0.02%)',
                                        'Elusive Trapper animal (0.04%)'], 'kill'),

    # ---- Events (seasonal events, mayor events) ----
    'DYE_HOLLY': ('Event Drops', None, 'gift'),          # Red Gifts (Season of Jerry)
    'DYE_MIDNIGHT': ('Event Drops',
                     _each(["Jumpin' Jack", 'Nightmare', 'Scarecrow'], '0.0001')
                     + _each(['Crazy Witch', 'Phantom Spirit', 'Scary Jerry', 'Trick or Treater', 'Werewolf',
                              'Wither Gourd', 'Wraith'], '0.001')
                     + _each(['Bat Piñata', 'Grim Reaper', 'Headless Horseman', 'Mega Bat'], '0.01')
                     + ['Phantom Fisher (0.002%)'], 'kill'),
    'DYE_MYTHOLOGICAL': ('Event Drops', None, 'kill'),   # Diana's Mythological Ritual creatures
    'DYE_PURE_BLUE': ('Event Drops', ['Raffle of the Century, MEDIUM reward'], None),
    'DYE_PURE_YELLOW': ('Event Drops', ['Raffle of the Century, MEDIUM reward'], None),

    # ---- Bought with in-game currencies ----
    'DYE_BINGO_BLUE': ('Shops & Auctions', ['Bingo Shop (500 Bingo Points)'], None),
    'DYE_CHOCOLATE': ('Shops & Auctions', ['Chocolate Shop (40B Chocolate, needs Chocolate Factory V)'], None),
    'DYE_PURE_BLACK': ('Shops & Auctions', ['Bits Shop (250k Bits)'], None),
    'DYE_PURE_WHITE': ('Shops & Auctions', ['Bits Shop (250k Bits)'], None),
    'DYE_DARK_PURPLE': ('Shops & Auctions', ['Dark Auction (0.25% chance to be offered in selected rounds)'], None),

    # ---- Everything else (each source has fewer than 3 dyes) ----
    'DYE_ARCHFIEND': ('Other Dyes', ['Archfiend Dice roll (0.015%)', 'High Class Archfiend Dice roll (0.15%)'], 'roll'),
    'DYE_MOCHA': ('Other Dyes', ['Brewing a tier I potion (0.000001%)', 'Brewing a tier II potion (0.00002%)',
                                 'Brewing a tier III potion (0.00004%)', 'Brewing a tier IV potion (0.0001%)',
                                 'Brewing a tier V potion (0.000133%)', 'Brewing a tier VI potion (0.0002%)',
                                 'Brewing a tier VII potion (0.0004%)', 'Brewing a tier VIII potion (0.001%)'], 'brew'),
    'DYE_NADESHIKO': ('Other Dyes', ['Supreme Experiment (0.00333%)', 'Transcendent Experiment (0.005%)',
                                     'Metaphysical Experiment (0.01%)'], 'experiment'),
}

# Animated dyes: bought with SkyBlock Gems (375 each) from a Fire Sale or one of Taylor's seasonal bundles.
FIRE_SALE = ['AURORA', 'BLACK_OPAL', 'FROG', 'JERRY', 'LAVA', 'LUCKY', 'OCEAN', 'PASTEL_SKY', 'PORTAL', 'ROSE', 'WARDEN']
TAYLOR = {
    'BEACH': '2026 Summer', 'BLACK_ICE': '2024 Winter', 'CHARCOAL': '2026 Summer', 'DUSK': '2026 Spring',
    'FOREST': '2026 Spring', 'HELLEBORE': '2025 Winter', 'KINGFISHER': '2025 Winter', 'MARINE': '2025 Fall',
    'OASIS': '2025 Spring', 'RED_TULIP': '2025 Summer', 'SLUDGE': '2026 Fall', 'SNOWFLAKE': '2024 Winter',
    'SPOOKY': '2025 Fall', 'SPIRIT': '2026 Fall', 'SUNFLOWER': '2025 Summer', 'SUNSET': '2025 Spring',
}
for _d in FIRE_SALE:
    DYES[f'DYE_{_d}'] = ('Fire Sale Dyes', ['Fire Sale (SkyBlock Gems), animated dye'], None)
for _d, _b in TAYLOR.items():
    DYES[f'DYE_{_d}'] = ("Taylor's Seasonal Bundles", [f"Taylor's {_b} Bundle (SkyBlock Gems), animated dye"], None)

# In-game names that changed after the NEU repo snapshot (wiki history: renamed 2026-12-08).
DYE_NAMES = {'DYE_COPPER': ('Brass Dye', 'Copper Dye')}  # id -> (current name, old name kept as chat alias)
