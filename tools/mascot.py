#!/usr/bin/env python3
"""Brings the widget's animated mascot into the app, with the sky behind it: few, large pixels, in flat colours with one darker
tone where the light, from the top left, does not reach.

The artwork is SpriteCook's frame sheets in spritecook/, already at one pixel per cell. Here they are cut on the grid and
reduced to the app's colours: nothing is resized and nothing is redrawn, except for lunch, whose food is drawn here on
SpriteCook's body, for the arms and the eyes of the party, too thin and too sleepy, for the pastimes bought with nuggets, drawn
here on the body that bobs under the headphones, and for the octopus, the mascot's other shape, which is in octopus.py. Shade and shadows are worked out here from the shapes, in volume(), so every pose, coat and
object gets them the same way. Sun, cloud and moon are cut from the scenes in spritecook/sky/; sky, grass and stars are flat
colours and single pixels, arranged around the mascot. Only one piece of sky moves at a time.

Usage: python3 tools/mascot.py               writes PNGs and layouts to app/src/main/res
       python3 tools/mascot.py previews DIR  writes a sheet and one animation per state to DIR
"""
import struct
import sys
import zlib
from pathlib import Path

import octopus

HERE = Path(__file__).resolve().parent
WIDTH, HEIGHT = 19, 14  # pixels of the grid, the same as in BadgeWidget.kt
# C body, K eyes, Y yellow, N laptop, H white, R anger.
LIGHT = dict(C='a797f2', K='1b1838', Y='ffc845', N='5d6080', H='f3efff', R='f0563a')
DARK = LIGHT | dict(C='b5a7f7', N='7d80a3', R='ff6f52')
# In SpriteCook's artwork every accessory is yellow: these three get their own colour, for light and dark theme.
# Pink is not used: in the app it means clock-out.
ACCESSORIES = dict(ball=('f0563a', 'ff6f52'), book=('2f62c9', '3f7cf0'), game=('3f9f4f', '5cc26c'), drink=('2f74d0', '3a82dc'))

# The good frames of each sheet: poses are numbered in this order.
SHEETS = dict(greeting=(0, 2, 3, 5), work=(0, 1, 3), ball=(0, 1, 2, 4), book=(0, 1, 2, 3, 6),
             coffee=(0, 6, 2), game=(0, 1, 4, 5, 6, 7), drawing=(0, 1, 3, 5, 7, 4), headphones=(0, 4, 2, 6), party=(0,), night=(0, 1, 3), sleep=(0, 1, 3), annoyed=(0,))
# Sheets where the mascot ends up higher than it should: its feet are brought back to the ground.
GROUNDED = {'game', 'party', 'annoyed'}
# Empty columns on the left of the sheet: still artwork has none.
MARGIN = dict(party=0, annoyed=0)
# Under the sky the moon is already there: whoever sleeps there loses its own.
SOURCE = dict(sleep='night')
# Each state: pose and milliseconds, in order. The Home screen only wakes up when the pose changes: pauses are free.
STATES = dict(
    greeting='0:2200 1:200 0:200 1:200 0:1800 2:200 0:1600 3:500',
    work='0:900 1:220 0:220 1:220 0:220 1:700 0:1800 2:500',
    ball='0:1500 1:140 2:300 3:140 0:200 1:140 2:300 3:140 0:2600',
    book='0:2600 1:180 2:220 3:2400 4:220 3:1800',
    headphones='0:420 1:160 2:260 1:160 0:420 1:160 2:260 1:160 0:420 3:1100',
    guitar='0:420 1:160 2:260 1:160 0:420 1:160 2:260 1:160 0:420 3:1100',
    bubbles='0:1400 1:300 2:260 3:420 4:520 5:260 6:900',
    coffee='0:2400 1:160 2:1500 1:160 0:2200 1:160 2:1200 1:160',
    game='0:700 1:400 3:400 4:400 1:400 3:400 5:300 0:600 1:400 4:400 0:1400 2:260 1:900',
    lunch='0:1800 1:420 2:260 3:260 2:260 3:260 2:1100 4:420 5:260 6:260 5:260 6:260 5:900 7:1500 5:1800',
    walk='0:130 1:130 2:130 3:130',
    walk_right='0:130 1:130 2:130 3:130',
    drink='0:700 1:160 2:1300 1:160 0:500 1:160 2:1100 1:160',
    drawing='0:1300 1:500 2:700 5:220 2:600 3:500 4:2800 0:300',
    party='0:260 1:70 2:150 1:70 0:200 1:70 2:150 1:70 0:900',
    night='0:1600 1:1600 0:1600 1:1200 2:500',
    sleep='0:1600 1:1600 0:1600 1:1200 2:500',
)
# Lunch has its own colours: B bun, S sesame, G lettuce, M meat, Y cheese, T cup and straw, for light and dark theme.
LUNCH = (dict(B='e39a45', S='fff0c9', G='4fae3c', M='7a4025', T='e2453a'), dict(B='eba552', S='fff0c9', G='5fc04a', M='8a4a2c', T='f2574a'))
# The burger whole, after one bite and after two, and the drink on the ground and at the mouth.
BURGERS = (('.BBBBB.', 'BSBBSBB', 'GGGGGGG', 'MYYMMYM', '.BBBBB.'),
           ('.BBBB', 'BSBB', 'GGGG', 'MYYMM', '.BBBB'),
           ('.BB', 'BS', 'GG', 'MYY', '.BB'))
# The pastimes bought with nuggets. The guitar is yellow like the other things, which shows on every coat: wood colour got lost
# on the warm ones. M is its neck, darker than any coat, and A its note, orange: it shows on the sky by day and by night.
# U is the rim of a soap bubble and W its glint. Light and dark theme.
GUITAR_TINTS = (dict(B=LIGHT['Y'], M='5c3018', A='e39a45'), dict(B=DARK['Y'], M='6b3a20', A='eba552'))
BUBBLE_TINTS = (dict(U='5fa9ea', W='ffffff'), dict(U='9fd0ff', W='e8f0ff'))
GUITAR = ('............BB', '.....BB...MMBB', '.BBB.BBBMMMM..', 'BBBBBBBBMM....', 'BBBKKBBB......', 'BBBBBBB.......', '.BBB..........')
NOTE = ('.A', '.A', 'AA')
WAND = ('.YY.', 'Y..Y', 'Y..Y', '.YY.', '.Y..', '.Y..')
FILM = ('....', '.UU.', '.UU.')
BUBBLE, BIG_BUBBLE = ('.U.', 'U.U', '.U.'), ('.UUU.', 'UW..U', 'U...U', 'U...U', '.UUU.')
POP, SMALL_POP = ('W...W', '.....', '.....', 'W...W'), ('W.W', '...', 'W.W')
DRINK = ('..T..', '..T..', 'HHHHH', '.TTT.', '.HHH.', '.TTT.', '.TTT.')
SIP = ('TTT...', '.HHHHH', '..TTT.', '..HHH.', '..TTT.')

# The break room of the water reminder. One character per pixel, with the colours of ROOM_TINTS: the dot is empty.
COOLER = ('..bbbb..', '.cbbbbB.', '.cbbbbB.', '.cbbbbB.', '.cbbbbB.', '.cbbbbB.', '..bbbB..', 'eeeeeeeE', 'eeeeeeeE', 'eBBeerrE', 'eBeeereE',
          'eMMMMMME', 'eeeeeeeE', 'eeeeeeeE', 'eeeeeeeE', 'eeeeeeeE', 'M......M')
COFFEE_CORNER = ('.MMMMMM....', '.MkkkkM....', '.MkykrM....', '.MMMMMM....', '.M..k.M....', '.M....M.e..', '.M.ee.M.ee.', '.MMMMMM.ee.', 'wwwwwwwwwww',
                 'ttttttttttt', 'tttttTttttt', 'tttttTttttt', 'ttwttTttwtt', 'tttttTttttt', 'tttttTttttt', 'TTTTTTTTTTT')
SNACKS = ('rrrrrrrrrrrR', 'rwwwwwwwwwrR', 'rrrrrrrrrrrR', 'rkkkkkkkkrrR', 'rkykgkokkreR', 'rkykgkokkrrR', 'rmmmmmmmmrkR', 'rkokbkykkrkR', 'rkokbkykkrkR', 'rmmmmmmmmrrR',
          'rkgkykpkkrrR', 'rkgkykpkkryR', 'rmmmmmmmmrrR', 'rrrrrrrrrrrR', 'rkkkkkkkkrrR', 'rkkkkkkkkrrR', 'rrrrrrrrrrrR', 'k.........k.')
DRINKS = ('BBBBBBBBBBBD', 'BcccccccbBBD', 'BcwwccccbBeD', 'BcwrrcccbBBD', 'BccrrcccbBkD', 'BccwwcccbBkD', 'BccrrcccbBBD', 'BccrrcccbBgD', 'BccrrcccbBrD', 'BcccccccbByD',
          'BBBBBBBBBBBD', 'BBBBBBBBBBBD', 'BBBBBBBBBBBD', 'BkkkkkkkkBBD', 'BkkkkkkkkBBD', 'BBBBBBBBBBBD', 'BBBBBBBBBBBD', 'k.........k.')
WINDOW = ('wwwwwwwwwwwwwww', 'wccccccwccccccw', 'wccccccwceecccw', 'wceecccweeeeccw', 'weeeeccwccccccw', 'wccccccwccccccw', 'wccccccwccccccw', 'wwwwwwwwwwwwwww')
TABLE = ('.......ee........', '.......ee........', '...wwwwwwwwwww...', '........m........', 'ooooo...m...ooooo', '..m.....m.....m..', '..m.....m.....m..', '.mmm..mmmmm..mmm.')
FERN = ('...g...', '.g.g.g.', 'g.ggG.g', '.ggGgG.', 'g.gGG.G', '..gGG..', '.eeeeE.', '.eeeeE.', '..eeE..', '..eeE..')
# Where each thing stands, from the left: a 2×2 shows as far as the snacks, a 4×2 the rest.
ROOM = ((COOLER, 2, 0), (COFFEE_CORNER, 11, 0), (SNACKS, 23, 0), (DRINKS, 37, 0), (WINDOW, 54, 11), (TABLE, 53, 0), (FERN, 74, 0), (FERN, 101, 0), (TABLE, 114, 0))
ROOM_TINTS = dict(b='7cc4ee', c='bfe6fa', B='3f7cf0', D='2f5fc0', e='f3efff', E='cfc8e6', r='f0563a', R='b93c26', M='5a576e', k='1b1838', y='ffc845',
                  w='fff1c2', t='d9a878', T='b98556', m='a9a7b8', g='3f9f4f', G='2c7a3d', o='f0893a', p='b79bf5')
# Wall, its lower band, skirting, and the two tiles of the floor: light and dark theme. By day the light comes from outside,
# after sunset from the lamps, if someone is there. With the dark theme the things are a little dimmer.
ROOM_WALLS = dict(
    day=(('e2f0ea', 'cfe4dc', 'b3cfc5', 'd8cdbf', 'c9bcab'), ('252a48', '2b3153', '3a4168', '4a4560', '403b55')),
    sunset=(('fbdcc0', 'f3c8a6', 'd9a888', 'dcb594', 'cda282'), ('4a3044', '543548', '663f4e', '6a4850', '5c3e4a')),
    lit=(('f6e7c6', 'ecd8b0', 'd2ba90', 'd8c39f', 'c6ae87'), ('4a3b4a', '503f4a', '655052', '705a55', '624e4d')),
    night=(('262b52', '222648', '1b1e3c', '2b2c4c', '242542'), ('14172f', '111429', '0c0e20', '1a1b33', '151629')),
)
LAMP = ('.....m.....',) * 10 + ('....mmm....', '..mmmmmmm..', '.mmmmmmmmm.', '...EEEEE...')
ROOM_LAMPS = range(17, 200, 29)
# The digits are the colours of the evening sky: background, moon and stars.
NIGHT_WINDOW = ('wwwwwwwwwwwwwww', 'w000000w000000w', 'w030000w002200w', 'w000000w022000w', 'w000030w022000w', 'w000000w002200w', 'w030000w000000w', 'wwwwwwwwwwwwwww')
# Frames as (light, led, neon), and how the room goes from one to the next, in milliseconds. Dark: the led of the coffee blinks
# and now and then a neon fails. The last frame of the switches stays on.
ROOM_FRAMES = dict(room=[('day', True, True)], room_sunset=[('sunset', True, True)], room_dusk=[('dusk', True, True)],
                   room_lit=[('lit', True, True)], room_lit_dusk=[('lit', True, True, 'dusk')],
                   room_night=[('night', True, True), ('night', False, True), ('night', True, False)])
ROOM_MOTIONS = dict(
    night=[('room_night_0', 2600), ('room_night_1', 500)] * 3 + [('room_night_0', 900), ('room_night_2', 90), ('room_night_0', 120), ('room_night_2', 60)],
    on=[('room_night_0', 450), ('room_lit_0', 80), ('room_night_0', 150), ('room_lit_0', 60), ('room_night_0', 90), ('room_lit_0', 1000)],
    off=[('room_lit_0', 500), ('room_night_0', 1000)],
)
# At dusk the lamps already serve, but the room is not as dark.
ROOM_MOTIONS |= {f'{switch}_dusk': [(frame.replace('lit', 'lit_dusk').replace('night', 'dusk'), ms) for frame, ms in ROOM_MOTIONS[switch]] for switch in ('on', 'off')}
ROOM_DIM = 0.14
# Below the floor, as many rows as the grass takes to thin out next door: one tile yes and one no, then a chip in between.
ROOM_HEIGHT = 36 + 3
# The bottle of the cooler: columns and rows, where it is in the room, how many levels it has. While the mascot drinks a few bubbles
# go up, as (column, row), then it is gone and the level below shows.
BOTTLE, COOLER_AT, BOTTLE_LEVELS = (6, 7), (3, 18), 12
BUBBLES, BUBBLE_STEP, BUBBLES_AFTER = ([(2, 6)], [(2, 5)], [(2, 4), (3, 6)], [(2, 3), (3, 5)], [(2, 2), (3, 4)], [(3, 3)]), 180, 900
# The states that leave something on the ground (the octopus has the same things, but wider headphones), and the row where the paws begin: above are eyes and what is worn.
LEFT_BEHIND, HELD = 'work lunch ball coffee book game drawing headphones headphones_octopus guitar bubbles'.split(), 9

# What the things on the ground do on their own: one small gesture each, then a pause. The drawing stays still. One trip lasts
# about 13 seconds: two rounds, and the mascot is back during the second pause.
LEFT_ROUND = 7000
# Steam, ant or note, wings: light and dark theme.
LEFT_TINTS = (dict(W='ffffff', A='1b1838', F='f0893a'), dict(W='cfd3f5', A='f3efff', F='f0893a'))

# Poses shown on their own, besides the first, which stands in for the animation when those are turned off: the reactions in Scene.kt.
ALONE = dict(greeting=(0, 2), lunch=(0, 3), ball=(0, 2), coffee=(0, 2), game=(0, 5), drawing=(0, 5), book=(0, 4), headphones=(0, 3), guitar=(0, 3), bubbles=(0, 3),
             annoyed=(0, 1, 2, 3, 4, 5))
# The coats, in the order of MascotColor.kt: body in the light theme; the dark one is a little lighter.
# They keep clear of sky, grass and the objects the mascot holds. Pink is not used: in the app it means clock-out.
COATS = dict(violet=(LIGHT['C'], DARK['C']), blue='5aaee6', teal='3fa9a5', mint='5cc9a0', olive='94a544', cream='ead3a4',
             apricot='f7a878', terracotta='cf7350', cocoa='9a6a55', taupe='a89f97')
# The markings of each shape, in the order of MascotForm, and the shade of the coat each one takes.
MARKS = dict(plain=None, ears='dark', belly='light', stripes='dark', patches='spot', mask='light')
OCTOPUS_MARKS = dict(plain=None, tips='tip', patches='spot', mask='light')
# The tips of the tentacles take the dark shade, except here: next to the laptop it would get lost.
TIPS = dict(taupe='806a55')
# By night dark ink would not show.
INK = 'b9b2e6'
# The light comes from the top left. The lower right edge of the body is a shade darker, and so is the ground between the feet:
# ink at this opacity over whatever is there, so that it suits every coat, marking and ground. The objects have their own darker tone.
SHADE, OBJECT_SHADE = 0.17, 0.2
# The colours of the objects that take the darker tone, and what is too small or too brief to count as an object: steam, ant or note, wings, ink, anger, bubbles.
SHADED, LOOSE = 'YNHBGMT', 'WAFIRU'

# The sky of the 4×1: three widths, depending on how many buttons there are. It is taller than the widget, which shows its lower part.
SKIES = dict(day='ball coffee lunch book game drawing headphones guitar bubbles greeting work', sunset='ball coffee lunch book game drawing headphones guitar bubbles greeting work',
             dusk='party coffee lunch book game drawing headphones guitar bubbles greeting work', evening='party coffee lunch book game drawing headphones guitar bubbles greeting work', night='sleep')
WIDTHS = (26, 33, 48)
SKY_HEIGHT, VISIBLE = 36, 18
SETTING_ROWS = 5  # of the sun, above the grass
FADE = 3  # columns on the left where the sky fades: nothing moves there
# The sky of the 2×2 and 4×2: columns, free ones to the right of the mascot, columns between clouds and rows they take.
PANORAMA, PANORAMA_RIGHT, CLOUD_SPACING, CLOUDS_HEIGHT = 200, 3, 25, 7
# Milliseconds for each pixel the cloud moves: any faster would be extra work for the Home screen.
CLOUD_STEP = 1500
# The confetti of the clock-out, in the colours of the app's: how many, milliseconds for each pixel they fall, and how long they lie on the grass.
CONFETTI, CONFETTI_STEP, CONFETTI_REST = 160, 80, 1200
# They wait for the nugget to be counted.
CONFETTI_DELAY = 2500
CONFETTI_TINTS = ('ffc845', 'f0563a', '3f7cf0', '3f9f4f')
# The nugget and its "+1", the same as in the app: DecorationArt.kt and NuggetFlight.kt.
NUGGET = ('..yyy.', '.ywwyy', 'yywyyY', 'yyyyYY', '.YYYY.')
PLUS_ONE = ('..#.....#.', '..#....##.', '#####...#.', '..#.....#.', '..#....###')
NUGGET_TINTS = dict(y='ffc845', Y='e09a1f', w='fff1c2', S='7a4312')
NUGGET_WIDTH = 30
# Where the mascot stands: free columns on the right, rows of ground under its feet.
RIGHT, BELOW = 2, 1
# Background, ground, sun or moon, cloud, stars, and the bands of the sky from the ground up: light and dark theme.
# At sunset the sun is halfway down, at dusk it is gone. At dawn they come in the opposite order.
SKY_TINTS = dict(
    day=(('d3eafb', 'b5dc9f', 'ffc845', 'ffffff'), ('203a63', '35604a', 'ffc845', '6f88b5')),
    sunset=(('e59bb0', 'a9b567', 'ff7f4a', 'ffe6d2', 'ffffff', 'ffd98f', 'ffc08a', 'f9a893'), ('46305f', '4d5b3c', 'ffa04d', 'a86a78', 'ffffff', 'c8693f', 'a04a4c', '6f3a5c')),
    dusk=(('575091', '4c5272', 'ffffff', 'a877a6', 'ffe9d6', 'f0957a', 'c97791', '8f619b'), ('22234d', '2a2f52', 'ffffff', '57427a', 'e8d6e6', '8a4552', '5f3a66', '3a3163')),
    evening=(('262a55', '3a3e70', 'ffe08a', 'cfd3f5'), ('1a1d42', '2b2f5c', 'ffe08a', 'b9bde6')),
)
# How many rows each band takes; the background goes on above. Here and there a band is one row taller, like a low cloud: every how
# many columns, and for how many.
SKY_BANDS, BAND_LAP, BAND_STEP = dict(sunset=(4, 5, 6), dusk=(3, 4, 6)), 31, 11
SKY_TINTS['night'] = SKY_TINTS['evening']


def read_png(path):
    """Pixel rows of an 8-bit RGB or RGBA PNG, not interlaced."""
    data = path.read_bytes()
    width, height, depth, kind, _, _, interlace = struct.unpack('>IIBBBBB', data[16:29])
    assert depth == 8 and kind in (2, 6) and interlace == 0, path
    channels = 3 if kind == 2 else 4
    i, compressed = 8, b''
    while i < len(data):
        length, = struct.unpack('>I', data[i:i + 4])
        if data[i + 4:i + 8] == b'IDAT':
            compressed += data[i + 8:i + 8 + length]
        i += length + 12
    raw, step = zlib.decompress(compressed), width * channels
    above, result = bytearray(step), []
    for y in range(height):
        filter_type, row = raw[y * (step + 1)], bytearray(raw[y * (step + 1) + 1:(y + 1) * (step + 1)])
        for x in range(step):
            a, b, c = row[x - channels] if x >= channels else 0, above[x], above[x - channels] if x >= channels else 0
            estimate = a + b - c
            paeth = min((a, b, c), key=lambda v: abs(estimate - v))
            row[x] = (row[x] + (0, a, b, (a + b) // 2, paeth)[filter_type]) % 256
        result.append([tuple(row[x:x + channels]) for x in range(0, step, channels)])
        above = row
    return result


def frame(sheet, n, ball=False, grounded=False, margin=2, eyes=True, anger=False):
    """One frame on the grid, feet at the bottom, reduced to the app's colours."""
    side = len(sheet)
    # Red is only for the anger mark: elsewhere it would steal the shaded pixels of the yellow.
    tints = {k: bytes.fromhex(v) for k, v in LIGHT.items() if k != 'R' or anger}
    pixels = {}
    for y, row in enumerate(sheet):
        for x, (r, g, b, alpha) in enumerate(row[n * side:(n + 1) * side]):
            # Neutral grey is SpriteCook's working background, left behind in some corners.
            if alpha >= 128 and not (max(r, g, b) - min(r, g, b) < 12 and 100 < g < 156):
                pixels[x - margin, y - side + HEIGHT] = min(tints, key=lambda k: sum((a - c) ** 2 for a, c in zip(tints[k], (r, g, b))))
    if grounded:
        down = HEIGHT - 1 - max(y for _, y in pixels)
        pixels = {(x, y + down): c for (x, y), c in pixels.items()}
    # The eyes SpriteCook made transparent: holes of a few pixels, all inside the body.
    # Not when cheering: there the holes are the air between arms and ears.
    seen = set()
    for start in [(x, y) for x in range(WIDTH) for y in range(HEIGHT) if (x, y) not in pixels]:
        hole, edge, queue = set(), set(), [] if start in seen else [start]
        while queue:
            x, y = q = queue.pop()
            if q in hole:
                continue
            hole.add(q)
            for v in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
                if v in pixels:
                    edge.add(pixels[v])
                elif 0 <= v[0] < WIDTH and 0 <= v[1] < HEIGHT:
                    queue.append(v)
                else:
                    edge.add(None)
        seen |= hole
        if eyes and edge == {'C'} and 2 <= len(hole) <= 4:
            pixels.update(dict.fromkeys(hole, 'K'))
    # The highlight on the ball, which SpriteCook turned back to the body colour.
    for (x, y), c in list(pixels.items()):
        if ball and c == 'C' and all(pixels.get((x + a, y + b)) == 'Y' for a, b in ((1, 0), (0, 1))) and 'Y' in (
                pixels.get((x, y - 1)), pixels.get((x + 1, y - 1))):
            pixels[x, y] = 'H'
    assert all(0 <= x < WIDTH and 0 <= y < HEIGHT for x, y in pixels), 'the artwork leaves the grid'
    return pixels


def lunch(coffee):
    """Bite, chew, bite, chew, sip. The body is the one with the coffee, without the cup and with its feet on the ground."""
    body = {(x, y + 1): c for (x, y), c in coffee.items() if c == 'C' and y < 10 or x > 8 and c == 'C'}
    body |= {(x, y): 'C' for y, row in {10: range(15), 11: range(14), 12: range(1, 13), 13: (2, 3, 4, 9, 10, 11)}.items() for x in row}
    open_eyes, closed_eyes = [(4, 7), (4, 8), (8, 7), (8, 8)], [(3, 7), (4, 7), (8, 7), (9, 7)]

    def pose(burger, eyes, up=0, drink=DRINK, drink_x=10, drink_y=7):
        pixels = body | dict.fromkeys(open_eyes, 'C') | dict.fromkeys(eyes, 'K')
        for shape, left, above in ((BURGERS[burger], 0, 9 - up), (drink, drink_x, drink_y)):
            pixels |= {(left + x, above + y): c for y, row in enumerate(shape) for x, c in enumerate(row) if c != '.'}
        return pixels

    return [pose(0, open_eyes), pose(0, closed_eyes, 1), pose(1, open_eyes), pose(1, closed_eyes), pose(1, closed_eyes, 1),
            pose(2, open_eyes), pose(2, closed_eyes), pose(2, closed_eyes, 0, SIP, 6, 8)]


def walk(meal):
    """Towards the left, where it looks. One foot at a time leaves the ground, and the body rises on the other."""
    body = {p: 'C' for p, c in meal.items() if c in 'CK' and p[1] < 12} | {(x, 12): 'C' for x in range(1, 13)}
    # What the burger and the drink were covering.
    body |= {(x, y): 'C' for y, wide in {7: 13, 8: 14, 9: 14, 10: 15, 11: 14}.items() for x in range(y == 7, wide)}
    body |= dict.fromkeys([(3, 7), (3, 8), (7, 7), (7, 8)], 'K')
    stand = body | dict.fromkeys([(x, 13) for x in (2, 3, 4, 9, 10, 11)], 'C')

    def step(foot):
        return {(x, y - 1): c for (x, y), c in stand.items()} | dict.fromkeys([(x, 13) for x in foot], 'C')

    return [stand, step((9, 10, 11)), stand, step((2, 3, 4))]


def drink(coffee):
    """The mug without its handle is a glass, with a light rim. With its coffee the mascot stands one row behind the mug; here
    it has just walked in and will walk off again, so it comes down with its feet on the ground. The glass stays where it was."""
    front = {x for (x, y), c in coffee[-1].items() if c == 'C' and y == HEIGHT - 2 and x < 8}
    result = []
    for pixels in coffee:
        glass = {p for p, c in pixels.items() if c == 'Y' and p[0] > 1}
        rim = min(y for _, y in glass)
        mascot = {(x, y + 1): c for (x, y), c in pixels.items() if c != 'Y'}
        # What the glass was covering and no longer does: the belly, and on the last row the foot in front.
        bared = {(x, y + 1) for x, y in glass if y + 1 < HEIGHT and (x in front if y + 2 == HEIGHT else x >= min(front))}
        result.append(mascot | dict.fromkeys(bared, 'C') | {p: 'H' if p[1] == rim else 'Y' for p in glass})
    return result


def cheer(pixels):
    """Both arms up, as thick as the paw that waves and as the one that holds the glass: SpriteCook's are one pixel thin, and
    look like whiskers. The body moves one column to the right and the tail two, to make room for them. And the eyes smile:
    SpriteCook's two dashes are those of a blink, and looked sleepy."""
    tail = {p for p in pixels if p[0] > 13 or p[0] == 13 and p[1] > 8}
    result = {(x + (2 if (x, y) in tail else 1), y): c for (x, y), c in pixels.items() if 0 < x < 13 or (x, y) in tail}
    result |= {(14, y): 'C' for x, y in tail if x == 13}
    # From the top: the air beside the head, open towards the sky or it would look like a slit, then the paw and the shoulder.
    shape = ('...', 'CC.', 'CC.', 'CCC', '.CC')
    arms = {(side, y): c for y, row in enumerate(shape, min(y for x, y in pixels if x == 0) - 1) for x, c in enumerate(row) for side in (x, 15 - x)}
    result = {p: c for p, c in result.items() if arms.get(p) != '.'} | {p: 'C' for p, c in arms.items() if c == 'C'}
    # One arch per eye, on the rows of the open ones: the right half of the dash is its top.
    for x, y in sorted(p for p, c in result.items() if c == 'K')[1::2]:
        result |= {(x - 1, y): 'C', (x - 1, y + 1): 'K', (x + 1, y + 1): 'K'}
    return result


def placed(shape, left, above):
    return {(left + x, above + y): c for y, row in enumerate(shape) for x, c in enumerate(row) if c != '.'}


def bare(frame):
    """The body under the headphones: their pixels go back to being body, except the band where it bridges the air between the ears."""
    band = min(y for (_, y), c in frame.items() if c == 'Y')
    return {p: 'C' if c == 'Y' else c for p, c in frame.items() if not (c == 'Y' and p[1] == band and 5 <= p[0] <= 8)}


def gaze(frame, shut):
    """The same body with its eyes open, or shut as in a blink."""
    low = max(y for (_, y), c in frame.items() if c == 'K')
    marks = [(x + side, low) for x in (4, 8) for side in (-1, 0, 1)] if shut else [(x, y) for x in (4, 8) for y in (low - 1, low)]
    return {p: 'C' if c == 'K' else c for p, c in frame.items()} | dict.fromkeys(marks, 'K')


def guitar(bob):
    """It keeps the beat with its whole body, as under the headphones, the guitar across its belly: on the stretch the guitar
    goes up with it and a note comes out, and at the end it shuts its eyes on the last one."""
    def pose(n, up=0, note=None):
        return bob[n] | placed(GUITAR, 0, 7 - up) | (placed(NOTE, *note) if note else {})

    return [pose(0), pose(1), pose(2, 1, (15, 0)), pose(3, note=(16, 1))]


def bubbles(bob):
    """It lifts the wand, blows with its eyes shut, and watches the bubble grow, fly off and burst while a smaller one follows.
    The wand is on the right, and the tail swings down: that corner of the sky is the only free one."""
    squashed, standing, stretched, dreamy = bob
    low, high = placed(WAND, 11, 8), placed(WAND, 11, 6)
    blowing, watching = gaze(stretched, True) | high, gaze(dreamy, False) | low
    return [standing | low, blowing | placed(FILM, 11, 6), blowing | placed(BUBBLE, 15, 5), blowing | placed(BIG_BUBBLE, 14, 2),
            watching | placed(BIG_BUBBLE, 14, 0) | placed(BUBBLE, 14, 6), watching | placed(POP, 14, 0) | placed(BUBBLE, 14, 5),
            dreamy | low | placed(SMALL_POP, 14, 3)]


def rim(of, inside):
    """The pixels [of] a shape on its lower right edge: those with nothing beyond them on the diagonal, which keeps the edge
    whole along a slope. What is one pixel thin has no edge: a tail would turn all dark."""
    return {(x, y) for x, y in of if (x + 1, y + 1) not in inside and (x - 1, y - 1) in inside}


def objects(things, corners=False):
    """What the mascot holds or wears, as groups of touching pixels: by a side, or with [corners] by a corner too.
    The eyes are no object: dark pixels on their own."""
    left, groups = {p for p, c in things.items() if c not in LOOSE}, []
    while left:
        group, queue = set(), [left.pop()]
        while queue:
            x, y = q = queue.pop()
            group.add(q)
            near = {(x + dx, y + dy) for dx in (-1, 0, 1) for dy in (-1, 0, 1) if corners or not (dx and dy)} & left
            left -= near
            queue += near
        if {things[p] for p in group} != {'K'}:
            groups.append(group)
    return groups


def volume(pixels, feet=None, lift=0):
    """What gives depth to a flat pose: the body pixels to darken, the shadow on the ground, and everything that is not body,
    where the colours on the lower right edge of an object are followed by a quote, their darker tone.

    The shadow lies on the last row, between and beside the [feet]: mid-jump those of the pose on the ground, and it shrinks
    by as many pixels as the [lift]."""
    body = {p for p, c in pixels.items() if c in 'Cc'}
    things = {p: c for p, c in pixels.items() if c not in 'Cc'}
    groups = objects(things)
    shade = rim(body, pixels.keys())
    for group in groups:
        things |= {p: things[p] + "'" for p in rim({p for p in group if things[p] in SHADED}, group)}
    low = [x for (x, y), c in (feet or pixels).items() if y >= HEIGHT - 2 and c not in LOOSE]
    shadow = {(x, HEIGHT - 1) for x in range(min(low) + lift, max(low) + 1 - lift) if (x, HEIGHT - 1) not in pixels} if low else set()
    return shade, shadow, things


def colors_of(state):
    """The colours of a state, for light and dark theme, each with its darker tone."""
    own = dict(lunch=LUNCH, guitar=GUITAR_TINTS, bubbles=BUBBLE_TINTS).get(state) or (
        [{'Y': color} for color in ACCESSORIES[state]] if state in ACCESSORIES else ({}, {}))
    themes = [base | dict(I=INK) | colors for base, colors in zip((LIGHT, DARK), own)]
    return [tints | {f"{k}'": mix(t, LIGHT['K'], OBJECT_SHADE) for k, t in tints.items() if k in SHADED} for tints in themes]


def mix(color, other, amount):
    return ''.join(f'{round(a + (b - a) * amount):02x}' for a, b in zip(bytes.fromhex(color), bytes.fromhex(other)))


def coat(name):
    """Body and shades of a coat, for light and dark theme. The patch around the eye is fainter, or the eye would get lost."""
    given = COATS[name]
    body, lighter = given if isinstance(given, tuple) else (given, mix(given, 'ffffff', 0.12))
    shades = dict(dark=mix(body, LIGHT['K'], 0.36), spot=mix(body, LIGHT['K'], 0.22), light=mix(body, 'ffffff', 0.6))
    shades['tip'] = TIPS.get(name, shades['dark'])
    return dict(body=body) | shades, dict(body=lighter) | shades


def markings(state, frames):
    """The pixels of each marking on every pose. They hang from the ears, not from the eyes: a blink must not move them."""
    def landmarks(pixels):
        body = {p for p, c in pixels.items() if c == 'C'}
        top = min(y for _, y in body)
        eyes = [(x, y) for (x, y), c in pixels.items() if c == 'K' and y < top + 8
                and any(pixels.get((x + a, y + b)) == 'C' for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))]
        return body, top, min(x for x, _ in eyes), max(x for x, _ in eyes), min(y for _, y in eyes) - top, max(y for _, y in eyes) - top

    _, _, first_left, first_right, eye_top, eye_bottom = landmarks(frames[0])
    half, lying = (first_right - first_left) // 2, state in ('sleep', 'night', 'annoyed')
    result = []
    for pixels in frames:
        body, top, left, right, _, _ = landmarks(pixels)
        # With the ball in front of an eye, the other one is enough.
        center = (left + right) // 2 if right - left >= half else right - half
        l, r, above, below, ground = center - half, center + half, top + eye_top, top + eye_bottom, max(y for _, y in body)
        # Where the ear starts: the patch under it stays on the head, and off a paw raised beside it.
        ear = min(x for x, y in body if y == top + 1)
        tests = dict(
            plain=lambda x, y: False,
            ears=lambda x, y: y <= top + 1 and x <= r + 4 or x > r + 6 and (y >= ground if lying else y < above),
            belly=lambda x, y: y >= below + 2 and abs(x - center) <= (3 if y > below + 2 else 2),
            stripes=lambda x, y: y in (top + 2, top + 3) and x - center in (-1, 1, 3) or r + 3 <= x <= r + 6 and y in ((below,) if lying else (below + 1, below + 3)),
            patches=lambda x, y: r - 1 <= x <= r + 2 and above - 1 <= y <= below + 1 or r + 1 <= x <= r + 4 and below + 3 <= y <= below + 4
                or ear <= x <= l and above - 3 <= y <= above - 2,
            mask=lambda x, y: l - 1 <= x <= r + 1 and above - 1 <= y <= below + 1 or l <= x <= r and y == below + 2,
        )
        result.append({mark: {p for p in body if test(*p)} for mark, test in tests.items()})
    return result


def poses():
    result = {state: [frame(read_png(HERE / 'spritecook' / f'{SOURCE.get(state, state)}.png'), n, state == 'ball', state in GROUNDED, MARGIN.get(state, 2), state != 'party', state == 'annoyed') for n in chosen]
             for state, chosen in SHEETS.items()}
    # The jump: the same pose, one and two pixels higher.
    result['party'] = [{(x, y - up): c for (x, y), c in cheer(result['party'][0]).items()} for up in range(3)]
    # Whoever gets woken up: just the dirty look, then the pulsing anger mark. The app puts the poses in sequence.
    # The artwork is SpriteCook's original sampled at one pixel per cell: its own reduction had lost the mark.
    awake = result['annoyed'][0]
    result['annoyed'] = [{p: c for p, c in awake.items() if c != 'R'}, awake,
                     {(x, y - (c == 'R')): c for (x, y), c in awake.items()}]
    result['lunch'] = lunch(result['coffee'][0])
    result['walk'] = walk(result['lunch'][0])
    # Towards the right it is the mirror image, so the tail still trails behind.
    result['walk_right'] = [{(WIDTH - 1 - x, y): c for (x, y), c in pixels.items()} for pixels in result['walk']]
    result['drink'] = drink(result['coffee'])
    result['sleep'] = [{p: c for p, c in pixels.items() if c != 'Y'} for pixels in result['sleep']]
    bob = [bare(pixels) for pixels in result['headphones']]
    result['guitar'], result['bubbles'] = guitar(bob), bubbles(bob)
    return result


def octopus_poses(all_poses):
    return octopus.poses(all_poses, BURGERS)


def cutout(name, x0, y0, x1, y1, background):
    """The pixels of one element of the scene, without the background."""
    rows = read_png(HERE / 'spritecook' / 'sky' / f'{name}.png')
    background = tuple(bytes.fromhex(background))
    return {(x - x0, y - y0) for y in range(y0, y1) for x in range(x0, x1) if rows[y][x][:3] != background}


def sun():
    """The disc with its tones: a darker edge on the lower right, like everything else under this light, and a lighter spot on the other side."""
    disc = cutout('sun', 4, 2, 12, 10, '7d95b1')
    return dict.fromkeys(disc, 0) | dict.fromkeys(rim(disc, disc), 1) | dict.fromkeys([(2, 1), (1, 2), (2, 2)], 2)


def moon():
    """The crescent, darker along its lower edge."""
    crescent = {(x, y) for x, y in cutout('moon', 18, 3, 29, 15, '1d243b') if x < 8 or y > 6}
    return dict.fromkeys(crescent, 0) | dict.fromkeys(rim(crescent, crescent), 1)


def cloud(name, *box):
    """A cloud, with its underside in the shade."""
    puff = cutout(name, *box)
    return dict.fromkeys(puff, 0) | {(x, y): 1 for x, y in puff if (x, y + 1) not in puff}


def tones(name, theme, tint):
    """The colours of what is in the sky [name], by tone: flat, the darker edge and the lighter spot. The sun turns towards
    orange and the moon towards gold; the clouds towards the sky behind them."""
    tints = SKY_TINTS[name][theme]
    if tint == 2:
        return {0: tints[2], 1: mix(tints[2], *(('f0563a', 0.26) if name in ('day', 'sunset') else ('e09a1f', 0.38))), 2: mix(tints[2], 'ffffff', 0.5)}
    return {0: tints[tint], 1: mix(tints[tint], tints[0], 0.4)}


def band(name, x, up):
    """The tint of the sky [up] rows above the ground. The columns count from the right, as in the app."""
    start = 0
    for n, tall in enumerate(SKY_BANDS.get(name, ())):
        start += tall
        if up < start + ((x + n * 13) % BAND_LAP < BAND_STEP):
            return 5 + n
    return 0


def sky(name, width, all_poses):
    """The pixels of the sky: 0 background, 1 ground, 2 sun or moon, 3 cloud or stars. On the left it dithers towards the text."""
    up, free = SKY_HEIGHT - VISIBLE, width - WIDTH - RIGHT + 1
    pixels = {(x, y): 1 if y >= SKY_HEIGHT - 2 else band(name, width - 1 - x, SKY_HEIGHT - 3 - y) for x in range(width) for y in range(SKY_HEIGHT)
             if x >= FADE or (x == 0 and y % 4 == 3) or (x == 1 and y % 2 == 0) or (x == 2 and y % 4 != 1)}

    def put(shape, x, y):
        # Sun or moon: the flat tone is the tint itself, the others go with it.
        pixels.update({(x + i, up + y + j): (2, tone) if tone else 2 for (i, j), tone in shape.items() if 0 <= x + i < width})

    narrow, wide = free < 10, free > 20
    if name == 'day':
        put(sun(), 5 if wide else 2, -2 if narrow else 2)
        return pixels
    if name == 'sunset':
        # In the narrow one it would peek out from behind the mascot.
        if not narrow:
            put(setting_sun(), 5 if wide else 2, VISIBLE - 2 - SETTING_ROWS)
        return pixels
    crescent = moon()
    if narrow:
        # Here the big moon would end up behind the mascot: its own fits, the one from the formats without a sky.
        small = {p for p, c in all_poses['night'][0].items() if c == 'Y'}
        small = {(x - min(x for x, _ in small), y - min(y for _, y in small)) for x, y in small}
        crescent = dict.fromkeys(small, 0) | dict.fromkeys(rim(small, small), 1)
    elif not wide:
        crescent = {(x, y): tone for (x, y), tone in crescent.items() if x < 10}
    if name != 'dusk':
        put(crescent, 8 if wide else 3 if narrow else 1, 2 if wide else 1 if narrow else 0)
    # A star touching the mascot, in any pose, would look like a smudge.
    mascot = {(x + width - WIDTH - RIGHT, y + VISIBLE - BELOW - HEIGHT) for state in SKIES[name].split() for p in all_poses[state] for x, y in p}
    stars = [(width - 9, 1), (width - 4, 5), (width - 15, 4), (width - 13, -4), (width - 5, -7), (width - 19, -9)]
    if wide:
        stars += [(4, 5), (5, 12), (free - 5, 9), (free - 3, 3), (free - 8, 13), (6, -5), (19, -3)]
    if name == 'dusk':
        stars = [(width - 9, 1), (width - 13, -4), (width - 5, -7)] + ([(free - 3, 3), (6, -5)] if wide else [])
    for x, y in stars:
        if all((x + i, y + j) not in mascot and pixels.get((x + i, up + y + j)) not in (2, (2, 1)) for i in (-1, 0, 1) for j in (-1, 0, 1)):
            pixels[x, up + y] = 4 if name == 'dusk' else 3
    return pixels


def setting_sun():
    return {(x, y): tone for (x, y), tone in sun().items() if y < SETTING_ROWS}


def suffix(name):
    """Of the pieces that change colour with the sky."""
    return f'_{name}' if name in SKY_BANDS else ''


def movement(name, width, pixels):
    """What moves in the sky, one step at a time: (piece, x, y, width, height, milliseconds). Null piece: nothing.

    It starts over every time the Home screen comes back on: the first movement has to come soon."""
    up, wide = SKY_HEIGHT - VISIBLE, width == WIDTHS[-1]
    if name != 'evening' and name != 'night':
        # Above the mascot's head: level with its face it would look like a smudge.
        origin, y = (16, -4) if wide else (12, -5) if width == 33 else (5, -7)
        lap = [*range(origin, width), *range(FADE - 12, origin)]
        return [(f'@drawable/sky_piece_cloud{suffix(name)}', x, up + y, 13, 5, CLOUD_STEP) for x in lap]
    return twinkling(sorted(p for p, c in pixels.items() if c == 3 and p[1] >= up - 7 and p[0] >= FADE), width - 20, up - 8)


def twinkling(stars, x0, y0):
    """The stars go out in turn; after the second one a shooting star leaves from the given point."""
    pause = lambda ms: (None, 0, 0, 1, 1, ms)
    steps = [pause(1200)]
    for i, (x, y) in enumerate(stars[::2] + stars[1::2]):
        steps += [('@color/sky_evening_background', x, y, 1, 1, 450), pause(1700 + i * 700 % 1500)]
        if i == 1:
            steps += [('@drawable/sky_piece_shooting_star', x0 + 2 * n, y0 + n, 3, 2, 90) for n in range(7)] + [pause(2500)]
    return steps


def panorama(all_poses):
    """The sky of the 2×2 and 4×2, the same as at the top of the app. Far wider than any widget, which cuts off its left:
    sun, moon and clouds are loose pieces, placed by the widget itself."""
    ground, mascot_x = SKY_HEIGHT - 2, PANORAMA - WIDTH - PANORAMA_RIGHT
    day = {(x, y): 1 if y >= ground else 0 for x in range(PANORAMA) for y in range(SKY_HEIGHT)}
    skies = {name: {(x, y): c or band(name, PANORAMA - 1 - x, ground - 1 - y) for (x, y), c in day.items()} for name in SKY_BANDS}
    evening = dict(day)
    mascot = {(x + mascot_x, y + ground + BELOW - HEIGHT) for state in f"{SKIES['evening']} {SKIES['night']}".split() for p in all_poses[state] for x, y in p}
    # The app's stars: one per cell, scattered but always the same.
    for a in range(PANORAMA // 9 + 1):
        for b in range(ground // 6 + 1):
            scattered = ((a * a + 3) * (b * 29 + 17) + a * 23) % 54
            x, y = PANORAMA - 1 - a * 9 - scattered % 9, b * 6 + scattered // 9
            if y < ground - 1 and all((x + i, y + j) not in mascot for i in (-1, 0, 1) for j in (-1, 0, 1)):
                evening[x, y] = 3
                # The first ones to come out, high up.
                if scattered % 4 == 0 and y < ground - 11:
                    skies['dusk'][x, y] = 4
    return dict(day=day, evening=evening) | skies


def clouds(pieces):
    """The app's row of clouds, one small and one big: it repeats every two, and that is where it starts over unnoticed."""
    strip = {}
    for n in range((PANORAMA + 2 * CLOUD_SPACING) // CLOUD_SPACING):
        shape, y = (pieces['cloud'][0], 2) if n % 2 else (pieces['big_cloud'][0], 0)
        strip |= {(n * CLOUD_SPACING + 5 + x, y + j): tone for (x, j), tone in shape.items()}
    return strip


def panorama_movement(name, pixels):
    ground = SKY_HEIGHT - 2
    if name != 'evening':
        return [(f'@drawable/sky_piece_clouds{suffix(name)}', n - 2 * CLOUD_SPACING, ground - 20, PANORAMA + 2 * CLOUD_SPACING, CLOUDS_HEIGHT, CLOUD_STEP)
                for n in range(2 * CLOUD_SPACING)]
    # Only the stars that even the smallest format shows.
    return twinkling(sorted(p for p, c in pixels.items() if c == 3 and p[0] >= PANORAMA - 34 and p[1] >= ground - 16), PANORAMA - 24, ground - 15)


def confetti():
    """One shower, frame by frame, as wide as the panorama: every format shows the part it has room for.

    The first ones are already halfway down, because the widget takes a moment to appear and the party is short."""
    ground, ahead, spread = SKY_HEIGHT - 2, 14, 32
    frames = []
    for step in range(ground - ahead + spread):
        frame = {}
        for n in range(CONFETTI):
            lands = ground - 1 + n % 2
            y = min(step + ahead - (n * n * 5 + n * 13) % 61 * spread // 61, lands)
            x = (n * 37 + 11) % PANORAMA + ((step + n) // 3 % 2 if y < lands else 0)
            if y >= 0 and x < PANORAMA:
                frame[x, y] = (n * n + n // 3) % len(CONFETTI_TINTS)
        frames.append(frame)
    return frames


def nugget(narrow, low):
    """The nugget found at the clock-out, as in the app (NuggetFlight.kt): it rises in front of the mascot, settles above its head
    next to "+1", then both fade. Pixels, opacity and milliseconds of each frame. The classic mascot stands on the last columns.

    Where the sky is [narrow] the writing would end up on the moon or outside: there the nugget leans to the right as it
    rises, and the two together stand above the head. In a [low] sky it stops right on the head, or the top would cut it."""
    ground, home = SKY_HEIGHT - 2, NUGGET_WIDTH - WIDTH + 4
    path = list(zip((34, 31, 27, 23, 20, 18, 18, 19) if low else (34, 30, 25, 21, 18, 16, 16, 17), (0, 0, 0, 2, 5, 7, 8, 8) if narrow else (0,) * 8))
    frames = [({}, 1, 300)]
    for n, (y, x) in enumerate(path + [(path[-1][0] - up, path[-1][1]) for up in (1, 2, 3)]):
        settled = n >= len(path) - 1
        frame = {(home + x + i, y + j): c for j, row in enumerate(NUGGET) for i, c in enumerate(row) if c != '.' and y + j <= ground}
        if settled:
            left = home + x - len(PLUS_ONE[0]) - (2 if narrow else 3)
            written = {(left + i, y + j) for j, row in enumerate(PLUS_ONE) for i, c in enumerate(row) if c == '#'}
            shade = {(i + a, j + b) for i, j in written for a, b in ((1, 0), (0, 1), (1, 1)) if j + b < y + len(PLUS_ONE)}
            frame |= dict.fromkeys(shade, 'S') | {(i, j): 'Y' if j == y + len(PLUS_ONE) - 1 else 'y' for i, j in written}
        fading = n - len(path) + 1
        frames.append((frame, 1 - max(fading, 0) / 4, 1500 if fading == 0 else 50))
    return frames


def dusk(night, day):
    """Halfway between the two, with the purple of the sky."""
    return {p: mix(mix(night[p], day[p], 0.33), 'b0508a', 0.13) for p in day}


def room(light, theme, led=True, neon=True, outside='evening'):
    """The break room, as wide as the panorama: the widget cuts off its right. Already in its colours, for a [light] and a theme.
    In the dark only what has a light of its own shows: the machines, unless [neon] is failing, and the [led] of the coffee.
    With the lights on, the window still shows what is [outside]."""
    if light == 'dusk':
        pixels = dusk(room('night', theme, led, neon), room('day', theme))
        # Halfway between light and dark the lamps would have the colour of the wall.
        for lamp in ROOM_LAMPS:
            for y, row in enumerate(LAMP):
                pixels |= {p: mix(pixels[p], LIGHT['K'], 0.35) for p in ((lamp - len(row) // 2 + x, y) for x, c in enumerate(row) if c == 'm')}
        return window(pixels, light, theme)
    ground, walls, sky = SKY_HEIGHT - 2, ROOM_WALLS[light][theme], SKY_TINTS['evening'][theme]
    pixels = {(x, y): walls[4 if y >= ground and (x // 4 + y - ground) % 2 else 3 if y >= ground else 2 if y == ground - 1 else 1 if y >= ground - 9 else 0]
              for x in range(PANORAMA) for y in range(SKY_HEIGHT)}
    pixels |= {(x, SKY_HEIGHT + y): walls[4 if y == 1 else 3] for x in range(PANORAMA) for y in range(3) if (x % 8 < 4 if y < 2 else x % 8 in (5, 6))}
    if light == 'lit':
        # The cones never touch: where two met, the wall between them would look like a stain.
        for lamp in ROOM_LAMPS:
            for y in range(len(LAMP), ROOM_HEIGHT):
                half = min(4 + (y - len(LAMP)) * 2 // 3, 11)
                for x in range(lamp - half, min(lamp + half + 1, PANORAMA)):
                    if (x, y) in pixels:
                        pixels[x, y] = mix(pixels[x, y], ('fff0b8', 'ffb45e')[theme], (0.5, 0.16)[theme])
    if light == 'night':
        for left, glow in ((23, 'ffb08a'), (37, '8fd0ff')):
            for x, y in pixels:
                far = max(left - x, x - left - 11, 17 - y, 0)
                if far < 4 and (neon or left == 23):
                    pixels[x, y] = mix(pixels[x, y], glow, (0.2, 0.13, 0.08, 0.04)[far])

    def shines(shape, x, y, c):
        if shape is SNACKS:
            return y == 1 and 1 <= x <= 9 or 3 <= y <= 11 and 1 <= x <= 8
        return shape is DRINKS and neon and 1 <= y <= 9 and 1 <= x <= 8 or shape is COFFEE_CORNER and led and c in 'yr'

    def tint(c, shining=False):
        color = mix(ROOM_TINTS[c], LIGHT['K'], 0 if light == 'lit' else ROOM_DIM * theme)
        return mix(color, ('1f2347', '12152c')[theme], 0.68) if light == 'night' and not shining else color

    for shape, left, above in ROOM:
        top = ground + BELOW - len(shape) - above
        for y, row in enumerate(NIGHT_WINDOW if shape is WINDOW and light != 'day' else shape):
            for x, c in enumerate(row):
                if c != '.':
                    pixels[left + x, top + y] = sky[int(c)] if c.isdigit() else tint(c, shines(shape, x, y, c))
    for lamp in ROOM_LAMPS:
        for y, row in enumerate(LAMP):
            for x, c in enumerate(row):
                if c != '.':
                    pixels[lamp - len(row) // 2 + x, y] = 'fff6c8' if c == 'E' and light == 'lit' else tint(c)
    if light == 'sunset':
        pixels = {p: mix(c, 'ff9450', 0.06) for p, c in pixels.items()}
        # The low sun throws the two panes on the wall in front.
        for pane in (25, 32):
            for y in range(5):
                for x in range(6):
                    p = pane + x + y // 2, 10 + y
                    pixels[p] = mix(pixels[p], 'ffc266', (0.6, 0.3)[theme])
    return window(pixels, light if light == 'sunset' else outside, theme)


def window(pixels, name, theme):
    """The bands of the sky through the panes, squeezed, with the setting sun or the first stars."""
    if name not in SKY_BANDS:
        return pixels
    left, top = next((x + 1, SKY_HEIGHT - 2 + BELOW - len(WINDOW) - above + 1) for shape, x, above in ROOM if shape is WINDOW)
    tints, bottom = SKY_TINTS[name][theme], top + len(WINDOW) - 3
    for y in range(top, bottom + 1):
        for x in (*range(left, left + 6), *range(left + 7, left + 13)):
            # In the middle of a lap, where the bands are straight.
            pixels[x, y] = tints[band(name, -1, (bottom - y) * 3)]
    if name == 'sunset':
        pixels |= {(left + x, bottom - y): tints[2] for y, columns in enumerate((range(1, 5), range(1, 5), range(2, 4))) for x in columns}
    else:
        pixels |= {(left + 1, top + 1): tints[4], (left + 10, top): tints[4]}
    return pixels


def bottle(light, theme, used, bubbles=()):
    """The water of the cooler, which goes down with every glass: [used] in half rows, the last one always stays. As the room is, already coloured.
    It covers the full bottle drawn there; the top row is always glass, so that the first glass already shows."""
    if light == 'dusk':
        return dusk(bottle('night', theme, used), bottle('day', theme, used))
    full = room(light, theme)
    wall, dark = full[COOLER_AT[0] - 2, COOLER_AT[1]], light == 'night' or theme

    def dim(color):
        return mix(color, ('1f2347', '12152c')[theme], 0.68) if light == 'night' else mix(color, LIGHT['K'], 0 if light == 'lit' else ROOM_DIM * theme)

    empty = mix(wall, dim('8cc4ea' if dark else 'd9f1fc'), 0.28 if dark else 0.55)
    above, half = divmod(used + 2, 2)
    pixels = {}
    for y in range(BOTTLE[1]):
        columns = range(1, 5) if y in (0, BOTTLE[1] - 1) else range(BOTTLE[0])
        for x in columns:
            water = full[COOLER_AT[0] + x, COOLER_AT[1] + y]
            if y < above:
                pixels[x, y] = mix(wall, dim('7fb4dc'), 0.75) if y == 0 or x in (columns[0], columns[-1]) else empty
            elif y == above and half:
                pixels[x, y] = mix(water, empty, 0.5)
            else:
                pixels[x, y] = mix(water, 'ffffff', 0.7) if (x, y) in bubbles else water
    return pixels


def left_behind(pixels):
    """What stays on the ground when the mascot goes for a drink. The same pixels as in its paws, or they would seem to change size:
    what it holds does not move, helmet and headphones come off the head, beside the rest if there is any."""
    yellow = {p: c for p, c in pixels.items() if c == 'Y'}
    # Worn is what ends above the paws: a wand that starts up there and reaches the ground is held, ring and all.
    worn = {p for group in objects(yellow, corners=True) if max(y for _, y in group) < HELD for p in group}
    held = {p: c for p, c in pixels.items() if c not in 'Cc' and p not in worn and not (c == 'K' and p[1] < HELD)}
    if not worn:
        return held
    right = max(x for x, _ in held) + 2 - min(x for x, _ in worn) if held else 0
    down = HEIGHT - 1 - max(y for _, y in worn)
    return held | {(x + right, y + down): 'Y' for x, y in worn}


def left_motions(left):
    """The things left behind, frame by frame, as (pixels, milliseconds). They never change size, and always end where they started."""
    def spots(state, color, points):
        return left[state] | dict.fromkeys(points, color)

    laptop, lunch, ball, book, game = (left[state] for state in 'work lunch ball book game'.split())
    light_off = spots('work', 'N', [p for p, c in laptop.items() if c == 'H'])

    # An ant comes out from behind the drink and goes back with a crumb.
    def ant(x, crumb=()):
        return {(x, 13): 'A', (x + 1, 13): 'A'} | dict.fromkeys(crumb, 'B') | lunch

    # Rolling only moves the highlight.
    corner = min(x for x, _ in ball), min(y for _, y in ball)
    shine = [(corner[0] + x, corner[1] + y) for x, y in ((1, 1), (3, 1), (3, 3), (1, 3))]

    def rolled(n):
        return {(x + n, y): 'H' if (x, y) == shine[n % 4] else 'Y' for x, y in ball}

    puff = [spots('coffee', 'W', points) for points in ([(3, 7)], [(3, 7), (4, 6)], [(4, 6), (3, 5)], [(3, 5), (4, 4)], [(4, 4)])]
    second_puff = [spots('coffee', 'W', points) for points in ([(4, 7)], [(4, 7), (5, 6)], [(5, 6), (4, 5)], [(4, 5), (5, 4)], [(5, 4)])]

    def butterfly(x, y, is_open):
        wings = [(x - 1, y - 1), (x + 1, y - 1), (x - 1, y), (x + 1, y)] if is_open else [(x + 1, y - 1), (x + 1, y)]
        return book | dict.fromkeys(wings, 'F') | {(x, y): 'A', (x, y + 1): 'A'}

    def flight(*points):
        return [(butterfly(x, y, n % 2 == 0), 170) for n, (x, y) in enumerate(points)]

    screen = [(x, y) for (x, y), c in game.items() if c in 'KH' and 3 <= x <= 6]
    dark = spots('game', 'K', screen)
    run = [(dark | {p: 'H'}, 180) for p in ((3, 12), (4, 12), (4, 11), (5, 10), (6, 11), (6, 12))]

    def note(state, x):
        return [(spots(state, 'A', [(x + n % 2, 6 - n), (x + n % 2, 5 - n), (x + n % 2, 4 - n), (x + n % 2 + 1, 4 - n)]), 260) for n in range(5)]

    # A bubble leaves the wand on its own, wobbles up and bursts.
    wand = left['bubbles']
    rising = [(wand | placed(BUBBLE, x, y), 260) for x, y in ((12, 5), (13, 4), (12, 3), (13, 2), (12, 1))] + [(wand | placed(SMALL_POP, 12, 0), 220)]

    motions = dict(
        work=[(laptop, 1800), (light_off, 300), (laptop, 300), (light_off, 300)],
        lunch=[(lunch, 1500), (ant(9), 200), (ant(8), 200), (ant(7), 700)] + [(ant(x, [(x, 12)]), 200) for x in (7, 8, 9, 10)],
        ball=[(ball, 1300)] + [(rolled(n), 160) for n in (1, 2, 3)] + [(rolled(4), 660)] + [(rolled(n), 200) for n in (3, 2, 1)],
        coffee=[(left['coffee'], 700)] + [(p, 320) for p in puff] + [(left['coffee'], 500)] + [(p, 320) for p in second_puff],
        book=[(book, 900)] + flight((16, 2), (14, 3), (12, 2), (10, 4), (8, 5), (6, 6))
            + [(butterfly(6, 7, is_open), ms) for is_open, ms in ((False, 700), (True, 200), (False, 500), (True, 200), (False, 500))]
            + flight((7, 5), (9, 4), (11, 2), (13, 3), (15, 2), (17, 1)),
        game=[(game, 1500)] + run * 2 + [(dark, 250), (spots('game', 'H', screen), 160), (dark, 250)],
        bubbles=[(wand, 900)] + rising + [(wand, 900)] + rising,
    ) | {state: [(left[state], 700)] + note(state, 5) + [(left[state], 700)] + note(state, 8) for state in ('headphones', 'headphones_octopus', 'guitar')}
    for state, frames in motions.items():
        frames.append((left[state], LEFT_ROUND - sum(ms for _, ms in frames)))
        assert frames[-1][1] > 1200 and all(0 <= x < WIDTH and 0 <= y < HEIGHT for pixels, _ in frames for x, y in pixels), state
    return motions


def rows(pixels, tints, backdrop='00000000', scale=1, width=WIDTH, height=HEIGHT):
    empty = bytes.fromhex(backdrop)
    colors = {c: bytes.fromhex(t + 'ff') for c, t in tints.items()}
    return [row for y in range(height)
            for row in [b''.join((colors[pixels[x, y]] if (x, y) in pixels else empty) * scale for x in range(width))] * scale]


def png(path, images, durations=()):
    """A PNG, or an animated APNG if there is more than one image."""
    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))

    width, height = len(images[0][0]) // 4, len(images[0])
    output = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 6, 0, 0, 0))
    if len(images) > 1:
        output += chunk(b'acTL', struct.pack('>II', len(images), 0))
    n = 0
    for i, rows in enumerate(images):
        data = zlib.compress(b''.join(b'\0' + r for r in rows), 9)
        if len(images) > 1:
            output += chunk(b'fcTL', struct.pack('>IIIIIHHBB', n, width, height, 0, 0, durations[i], 1000, 0, 0))
            n += 1
        if i == 0:
            output += chunk(b'IDAT', data)
        else:
            output += chunk(b'fdAT', struct.pack('>I', n) + data)
            n += 1
    Path(path).write_bytes(output + chunk(b'IEND', b''))


def side_by_side(*images):
    return [b''.join(r) for r in zip(*images)]


def shots(state):
    return [tuple(map(int, shot.split(':'))) for shot in STATES[state].split()]


def jump(state, frames, n):
    """Mid-jump the shadow stays where the feet were, and shrinks: the arguments of volume() for the pose [n]."""
    return (frames[0], n) if state == 'party' else (None, 0)


def composed(pixels, tints, backdrop, feet=None, lift=0, scale=1):
    """A pose as it ends up looking, on a flat backdrop: what the layers of mascot() add up to."""
    shade, shadow, things = volume(pixels, feet, lift)
    look = {p: tints[c.upper()] for p, c in (pixels | things).items()}
    look |= {p: mix(look[p], LIGHT['K'], SHADE) for p in shade} | {p: mix(backdrop, LIGHT['K'], SHADE) for p in shadow}
    return rows(look, {t: t for t in look.values()}, backdrop + 'ff', scale)


def previews(folder):
    folder.mkdir(exist_ok=True)
    all_poses, shapes = [], poses()
    shapes |= {f'octopus-{state}': frames for state, frames in octopus_poses(shapes).items()}
    for name, frames in shapes.items():
        state = name.removeprefix('octopus-')
        light, dark = colors_of(state)

        def both(scale, count=len(frames)):
            return [[composed(p, tints, backdrop, *jump(state, frames, n), scale) if p else rows({}, {}, backdrop + 'ff', scale)
                     for n, p in enumerate(frames + [{}] * (count - len(frames)))] for tints, backdrop in ((light, 'ffffff'), (dark, '0d0c22'))]

        all_poses += [line for theme in both(12, 8) for line in side_by_side(*theme)]
        if state not in STATES:
            continue
        images = [side_by_side(*pair) for pair in zip(*both(16))]
        png(folder / f'mascot-{name}.png', [images[n] for n, _ in shots(state)], [ms for _, ms in shots(state)])
    png(folder / 'mascot-poses.png', [all_poses])


HEADER = '''<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by tools/mascot.py. {} -->
'''


def bitmap(name, tint=''):
    """Unfiltered, so the pixels stay crisp. The tint is a colour of the coat, set by the theme of whoever shows it, or a colour of its own."""
    tint = tint and f' android:tint="{tint if tint.startswith("@") else f"?attr/{tint}"}"'
    return f'<bitmap android:antialias="false" android:filter="false" android:src="@drawable/{name}"{tint} />'


def still(name):
    return HEADER.format('Unfiltered, so the pixels stay crisp.') + f'''<bitmap xmlns:android="http://schemas.android.com/apk/res/android"
    android:antialias="false"
    android:filter="false"
    android:src="@drawable/{name}" />
'''


def inset(step, width, indent, fade=FADE):
    """A piece in its place in the sky, as fractions: this way it follows the size of the widget."""
    piece, x, y, wide, tall, _ = step
    total = width - fade

    def percent(n, up):
        # Just past the exact value: Android truncates, and rounding would shift the piece by one pixel.
        return f'{n / up * 100 + (0.01 if n > 0 else -0.01 if n < 0 else 0):.4f}%'

    x -= fade
    inner = (f'<bitmap android:antialias="false" android:filter="false" android:src="{piece}" />' if piece.startswith('@drawable')
              else f'<color android:color="{piece}" />')
    return (f'<inset{indent} android:insetLeft="{percent(x, total)}" android:insetTop="{percent(y, SKY_HEIGHT)}"'
            f' android:insetRight="{percent(total - x - wide, total)}" android:insetBottom="{percent(SKY_HEIGHT - y - tall, SKY_HEIGHT)}">{inner}</inset>')


def animation(name):
    """The layout a widget is able to animate."""
    return HEADER.format('In a widget only ProgressBar starts an animation on its own, and stops it when out of sight.') + f'''<ProgressBar xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:importantForAccessibility="no"
    android:indeterminate="true"
    android:indeterminateDrawable="@drawable/{name}"
    android:indeterminateOnly="true" />
'''


def icon(res):
    """The app icon: a clock hanging like a badge, with check-mark hands. The artwork is SpriteCook's; lanyard, shadow and background are made here."""
    side, pixel = 432, 9  # 108dp at quadruple density; at most the central 288 square is visible
    tints = dict(W='f3efff', K='1b1838', Y='ffc845', C='a797f2', P='d5ccfa')
    rgb = {k: bytes.fromhex(t) for k, t in tints.items()}
    sheet = read_png(HERE / 'spritecook' / 'icon.png')
    clock = {(x, y): min(rgb, key=lambda k: sum((a - b) ** 2 for a, b in zip(rgb[k], p)))
                for y, row in enumerate(sheet) for x, p in enumerate(row) if p[3] >= 128}
    lanyard = {(x, y): 'K' if x in (11, 16) else 'W' for y in range(-12, 1) for x in range(11, 17)}
    shadow = {(x + k, y + k): 'O' for x, y in clock for k in range(1, 40)}
    left, above = (side - 28 * pixel) // 2, 236 - 16 * pixel

    def layer(name, shape, colors, empty):
        png(res / 'drawable-nodpi' / f'{name}.png', [[b''.join(
            bytes.fromhex(colors.get(shape.get(((x - left) // pixel, (y - above) // pixel)), empty))
            for x in range(side)) for y in range(side)]])

    layer('icon_background', shadow, dict(O='9483e6ff'), 'a797f2ff')
    layer('icon_foreground', lanyard | clock, {k: t + 'ff' for k, t in tints.items()}, '00000000')
    # In the single-colour version frame, hands and marks remain; the dial is empty and the clip fainter.
    layer('icon_monochrome', lanyard | clock, dict(K='ffffffff', C='ffffffff', Y='ffffff99'), '00000000')


def write_motion(res, motion, movements, width, fade=FADE):
    steps = '\n'.join(
        f'    <item android:duration="{p[-1]}">{inset(p, width, "", fade)}</item>' if p[0]
        else f'    <item android:drawable="@android:color/transparent" android:duration="{p[-1]}" />' for p in movements)
    (res / 'drawable' / f'{motion}.xml').write_text(HEADER.format('A piece of sky that moves one pixel at a time.') +
        f'<animation-list xmlns:android="http://schemas.android.com/apk/res/android"\n    android:oneshot="false">\n{steps}\n</animation-list>\n')
    (res / 'layout' / f'{motion}.xml').write_text(animation(motion))


def resources(res):
    icon(res)
    for folder in ('drawable-nodpi', 'drawable-night-nodpi'):
        (res / folder).mkdir(exist_ok=True)
        for old in [*(res / folder).glob('mascot_*.png'), *(res / folder).glob('sky_*.png')]:
            old.unlink()
    for old in [*(res / 'drawable').glob('mascot_*.xml'), *(res / 'layout').glob('mascot_*.xml'),
                    *(res / 'drawable').glob('sky_*.xml'), *(res / 'layout').glob('sky_*.xml')]:
        old.unlink()
    all_poses = poses()
    octopuses = octopus_poses(all_poses)
    # The sky keeps clear of both shapes.
    every_pose = {state: frames + octopuses[state] for state, frames in all_poses.items()}
    for name in SKIES:
        for width in WIDTHS:
            pixels = sky(name, width, every_pose)
            for folder, tints in zip(('drawable-nodpi', 'drawable-night-nodpi'), SKY_TINTS[name]):
                png(res / folder / f'sky_{name}_{width}_0.png', [rows(pixels, dict(enumerate(tints)) | {
                    (2, tone): tint for tone, tint in tones(name, folder == 'drawable-night-nodpi', 2).items()}, width=width, height=SKY_HEIGHT)])
            (res / 'drawable' / f'sky_{name}_{width}.xml').write_text(still(f'sky_{name}_{width}_0'))
            motion = f'sky_motion_{name}_{width}'
            write_motion(res, motion, movement(name, width, pixels), width)
    # The loose pieces: in the app the sky is as wide as the screen and is put together there.
    pieces = dict(
        sun=(sun(), 'day', 2),
        cloud=(cloud('sun', 31, 3, 44, 8, '7d95b1'), 'day', 3),
        big_cloud=(cloud('clouds', 33, 7, 47, 14, '808f9a'), 'day', 3),
        shooting_star=(dict.fromkeys([(0, 0), (1, 0), (2, 1)], 0), 'evening', 3),
        moon=(moon(), 'evening', 2),
    )
    pieces['clouds'] = (clouds(pieces), 'day', 3)
    pieces['setting_sun'] = (setting_sun(), 'sunset', 2)
    pieces |= {f'{piece}_{name}': (pieces[piece][0], name, 3) for name in SKY_BANDS for piece in ('cloud', 'big_cloud', 'clouds')}
    for name in ('sun', 'setting_sun', 'moon', 'clouds', *(f'clouds_{name}' for name in SKY_BANDS)):
        (res / 'drawable' / f'sky_{name}.xml').write_text(still(f'sky_piece_{name}'))
    # The grass thins out downwards, towards the text.
    fringe = {(x, y): 1 for x in range(PANORAMA) for y in range(3) if (x % 4 != 1, x % 2 == 0, x % 4 == 3)[y]}
    for name, pixels in panorama(every_pose).items():
        for folder, tints in zip(('drawable-nodpi', 'drawable-night-nodpi'), SKY_TINTS[name]):
            png(res / folder / f'sky_{name}_panorama_0.png', [rows(pixels, dict(enumerate(tints)), width=PANORAMA, height=SKY_HEIGHT)])
            png(res / folder / f'sky_{name}_fringe_0.png', [rows(fringe, dict(enumerate(tints)), width=PANORAMA, height=3)])
        for part in ('panorama', 'fringe'):
            (res / 'drawable' / f'sky_{name}_{part}.xml').write_text(still(f'sky_{name}_{part}_0'))
        write_motion(res, f'sky_motion_{name}_panorama', panorama_movement(name, pixels), PANORAMA, fade=0)
    for i, folder in enumerate(('drawable-nodpi', 'drawable-night-nodpi')):
        for name, (shape, when, tint) in pieces.items():
            if i and tones(when, 0, tint) == tones(when, 1, tint):
                continue  # Same by day and by night: one is enough.
            png(res / folder / f'sky_piece_{name}.png', [rows(
                shape, tones(when, i, tint),
                width=PANORAMA + 2 * CLOUD_SPACING if name.startswith('clouds') else max(x for x, _ in shape) + 1, height=max(y for _, y in shape) + 1)])
        colors = {f'sky_{q}_{n}': SKY_TINTS[q][i][k] for q in ('day', *SKY_BANDS, 'evening') for k, n in enumerate(('background', 'ground'))}
        colors |= {f'sky_{q}_band_{n}': SKY_TINTS[q][i][5 + n] for q, bands in SKY_BANDS.items() for n in range(len(bands))}
        colors['sky_dusk_stars'] = SKY_TINTS['dusk'][i][4]
        colors['sky_stars'] = SKY_TINTS['evening'][i][3]
        (res / ('values', 'values-night')[i] / 'sky.xml').write_text(HEADER.format('The colours of the sky.') + '<resources>\n' + ''.join(
            f'    <color name="{n}">#{t.upper()}</color>\n' for n, t in colors.items()) + '</resources>\n')
    shower = confetti()
    for n, pixels in enumerate(shower):
        png(res / 'drawable-nodpi' / f'sky_confetti_{n}.png', [rows(pixels, dict(enumerate(CONFETTI_TINTS)), width=PANORAMA, height=SKY_HEIGHT)])
    durations = [CONFETTI_STEP] * (len(shower) - 1) + [CONFETTI_REST]
    items = '\n'.join(f'''    <item android:duration="{ms}">
        <bitmap android:antialias="false" android:filter="false" android:src="@drawable/sky_confetti_{n}" />
    </item>''' for n, ms in enumerate(durations))
    # Not oneshot, which would leave the last frame on: the long pause outlasts the party.
    (res / 'drawable' / 'sky_confetti.xml').write_text(HEADER.format('One shower of confetti, then nothing.') + f'''<animation-list xmlns:android="http://schemas.android.com/apk/res/android"
    android:oneshot="false">
    <item android:drawable="@android:color/transparent" android:duration="{CONFETTI_DELAY}" />
{items}
    <item android:drawable="@android:color/transparent" android:duration="60000" />
</animation-list>
''')
    (res / 'layout' / 'sky_confetti.xml').write_text(animation('sky_confetti'))
    for name in ('sky_nugget', 'sky_nugget_narrow', 'sky_nugget_low', 'sky_nugget_narrow_low'):
        items = ''
        for n, (pixels, opacity, ms) in enumerate(nugget('narrow' in name, 'low' in name)):
            if pixels:
                png(res / 'drawable-nodpi' / f'{name}_{n}.png', [rows(pixels, NUGGET_TINTS, width=NUGGET_WIDTH, height=SKY_HEIGHT)])
                items += f'''    <item android:duration="{ms}">
        <bitmap android:alpha="{opacity}" android:antialias="false" android:filter="false" android:src="@drawable/{name}_{n}" />
    </item>
'''
            else:
                items += f'    <item android:drawable="@android:color/transparent" android:duration="{ms}" />\n'
        (res / 'drawable' / f'{name}.xml').write_text(HEADER.format('The nugget of the day, then nothing.') + f'''<animation-list xmlns:android="http://schemas.android.com/apk/res/android"
    android:oneshot="false">
{items}    <item android:drawable="@android:color/transparent" android:duration="60000" />
</animation-list>
''')
        (res / 'layout' / f'{name}.xml').write_text(animation(name))
        (res / 'drawable' / f'{name}_still.xml').write_text(HEADER.format('The nugget of the day where it stops.') + f'''<bitmap xmlns:android="http://schemas.android.com/apk/res/android"
    android:antialias="false"
    android:filter="false"
    android:src="@drawable/{name}_8" />
''')
    held = all_poses | dict(headphones_octopus=octopuses['headphones'])
    left = {state: left_behind(held[state][0]) for state in LEFT_BEHIND}
    motions = left_motions(left)
    # The first is the still one; those that come back are written once.
    left_frames = {state: [left[state]] for state in LEFT_BEHIND}
    for state, frames in motions.items():
        for pixels, _ in frames:
            if pixels not in left_frames[state]:
                left_frames[state].append(pixels)
        items = '\n'.join(f'''    <item android:duration="{ms}">
        {bitmap(f'mascot_left_{state}_{left_frames[state].index(pixels)}')}
    </item>''' for pixels, ms in frames)
        (res / 'drawable' / f'mascot_left_motion_{state}.xml').write_text(HEADER.format('One small gesture, then a pause.') +
            f'<animation-list xmlns:android="http://schemas.android.com/apk/res/android"\n    android:oneshot="false">\n{items}\n</animation-list>\n')
        (res / 'layout' / f'mascot_left_motion_{state}.xml').write_text(animation(f'mascot_left_motion_{state}'))
    for i, folder in enumerate(('drawable-nodpi', 'drawable-night-nodpi')):
        for name, frames in ROOM_FRAMES.items():
            for n, frame in enumerate(frames):
                pixels = room(frame[0], i, *frame[1:])
                png(res / folder / f'{name}_{n}.png', [rows(pixels, {t: t for t in pixels.values()}, width=PANORAMA, height=ROOM_HEIGHT)])
        for state in LEFT_BEHIND:
            for n, pixels in enumerate(left_frames[state]):
                png(res / folder / f'mascot_left_{state}_{n}.png', [rows(volume(pixels)[2], colors_of(state)[i] | LEFT_TINTS[i])])
    for name in ROOM_FRAMES:
        (res / 'drawable' / f'{name}.xml').write_text(still(f'{name}_0'))
    cooler(res)
    for name, steps in ROOM_MOTIONS.items():
        items = '\n'.join(f'''    <item android:duration="{ms}">
        {bitmap(frame)}
    </item>''' for frame, ms in steps)
        (res / 'drawable' / f'room_motion_{name}.xml').write_text(HEADER.format('The lights of the break room.') +
            f'<animation-list xmlns:android="http://schemas.android.com/apk/res/android"\n    android:oneshot="{str(name != "night").lower()}">\n{items}\n</animation-list>\n')
        (res / 'layout' / f'room_motion_{name}.xml').write_text(animation(f'room_motion_{name}'))
    for state in LEFT_BEHIND:
        (res / 'drawable' / f'mascot_left_{state}.xml').write_text(still(f'mascot_left_{state}_0'))
    mascot(res, all_poses, octopuses)


def cooler(res):
    """One image per level and light. The arrays go by level."""
    arrays = {}

    def motion(name, level, steps):
        items = '\n'.join(f'''    <item android:duration="{ms}">
        {bitmap(frame)}
    </item>''' if frame else f'    <item android:drawable="@android:color/transparent" android:duration="{ms}" />' for frame, ms in steps)
        (res / 'drawable' / f'cooler_{name}_{level}.xml').write_text(HEADER.format('The water of the cooler.') +
            f'<animation-list xmlns:android="http://schemas.android.com/apk/res/android"\n    android:oneshot="true">\n{items}\n</animation-list>\n')
        (res / 'layout' / f'cooler_{name}_{level}.xml').write_text(animation(f'cooler_{name}_{level}'))
        arrays.setdefault(f'cooler_{name}', []).append(f'@layout/cooler_{name}_{level}')

    for level in range(BOTTLE_LEVELS):
        for light in ('day', 'sunset', 'dusk', 'lit', 'night'):
            empty = light in ('dusk', 'night')
            frames = [()] if empty else [(), *BUBBLES]
            looks = [[bottle(light, theme, level, bubbles) for bubbles in frames] for theme in (0, 1)]
            # Where there is no water left there are no bubbles: those frames are the still one.
            shown = [f'cooler_{light}_{level}_{n if looks[0][n] != looks[0][0] else 0}' for n in range(len(frames))]
            for name, *pair in zip(shown, *looks):
                for folder, pixels in zip(('drawable-nodpi', 'drawable-night-nodpi'), pair):
                    png(res / folder / f'{name}.png', [rows(pixels, {t: t for t in pixels.values()}, width=BOTTLE[0], height=BOTTLE[1])])
            (res / 'drawable' / f'cooler_{light}_{level}.xml').write_text(still(shown[0]))
            arrays.setdefault(f'cooler_{light}', []).append(f'@drawable/cooler_{light}_{level}')
            if not empty:
                motion(f'drink_{light}', level, [(shown[0], BUBBLES_AFTER)] + [(name, BUBBLE_STEP) for name in shown[1:]] * 2 + [(shown[0], 200), (None, 1000)])
        for name in ('on', 'off', 'on_dusk', 'off_dusk'):
            # room_lit_dusk_0 only differs in the window.
            motion(name, level, [(f'cooler_{frame.split("_")[1]}_{level}_0', ms) for frame, ms in ROOM_MOTIONS[name]])
    (res / 'values' / 'cooler.xml').write_text(HEADER.format('The water of the cooler, by level.') + '<resources>\n' + ''.join(
        f'    <array name="{name}">\n' + ''.join(f'        <item>{item}</item>\n' for item in items) + '    </array>\n' for name, items in arrays.items()) + '</resources>\n')


def mascot(res, all_poses, octopuses):
    """The layers of a pose: body and marking in white, tinted by the coat, and the rest in its own colours. Under them the shadow
    on the ground, and between body and objects the shade on the body: both in white, tinted with see-through ink.

    A widget sees one coat through one layout per colour: its theme sets the tints, and the layout of the state goes inside."""
    android = 'xmlns:android="http://schemas.android.com/apk/res/android"'
    white, arrays = dict(C='ffffff'), {}
    # In the arrays the versions of one shape come before those of the next; a pose that one lacks is its last.
    shapes = (('mascot', all_poses, markings, MARKS), ('mascot_octopus', octopuses, octopus.markings, OCTOPUS_MARKS))
    for prefix, frames_by_state, marked_by, marks in shapes:
        for state, frames in frames_by_state.items():
            marked = marked_by(state, frames)
            for n, pixels in enumerate(frames):
                pose = f'{prefix}_{state}_{n}'
                shade, shadow, details = volume(pixels, *jump(state, frames, n))
                for layer, where in (('shade', shade), ('shadow', shadow)):
                    if where:
                        png(res / 'drawable-nodpi' / f'{pose}_{layer}.png', [rows(dict.fromkeys(where, 'C'), white)])
                light, dark = [rows(details, tints) for tints in colors_of(state)]
                png(res / 'drawable-nodpi' / f'{pose}_details.png', [light])
                if dark != light:
                    png(res / 'drawable-night-nodpi' / f'{pose}_details.png', [dark])
                png(res / 'drawable-nodpi' / f'{pose}_body.png', [rows({p: 'C' for p, c in pixels.items() if c in 'Cc'}, white)])
                for mark, tone in marks.items():
                    # The shadow has a name: whoever lifts the mascot off the ground, as the app does when it hops, can leave it out.
                    layers = [f'<item android:id="@+id/mascot_shadow">{bitmap(f"{pose}_shadow", "@color/mascot_shade")}</item>'] if shadow else []
                    layers.append(f'<item>{bitmap(f"{pose}_body", "mascotBody")}</item>')
                    if marked[n][mark]:
                        png(res / 'drawable-nodpi' / f'{pose}_{mark}_mark.png', [rows(dict.fromkeys(marked[n][mark], 'C'), white)])
                        layers.append(f'<item>{bitmap(f"{pose}_{mark}_mark", f"mascot{tone.capitalize()}")}</item>')
                    if shade:
                        layers.append(f'<item>{bitmap(f"{pose}_shade", "@color/mascot_shade")}</item>')
                    layers.append(f'<item>{bitmap(f"{pose}_details")}</item>')
                    (res / 'drawable' / f'{pose}_{mark}.xml').write_text(HEADER.format('Shadow, body, marking, shade and the rest.') + f'<layer-list {android}>\n' + ''.join(
                        f'    {layer}\n' for layer in layers) + '</layer-list>\n')
            for n in ALONE.get(state, (0,)):
                arrays.setdefault(f'mascot_{state}_{n}', []).extend(f'@drawable/{prefix}_{state}_{min(n, len(frames) - 1)}_{mark}' for mark in marks)
            if state not in STATES:
                continue
            for mark in marks:
                items = '\n'.join(f'    <item android:drawable="@drawable/{prefix}_{state}_{n}_{mark}" android:duration="{ms}" />' for n, ms in shots(state))
                (res / 'drawable' / f'{prefix}_{state}_{mark}.xml').write_text(
                    HEADER.format('One loop of the animation.') + f'<animation-list {android}\n    android:oneshot="false">\n{items}\n</animation-list>\n')
                (res / 'layout' / f'{prefix}_{state}_{mark}.xml').write_text(animation(f'{prefix}_{state}_{mark}'))
                arrays.setdefault(f'mascot_{state}', []).append(f'@drawable/{prefix}_{state}_{mark}')
                arrays.setdefault(f'mascot_{state}_layouts', []).append(f'@layout/{prefix}_{state}_{mark}')
    for name in COATS:
        (res / 'layout' / f'mascot_coat_{name}.xml').write_text(HEADER.format('The coat: whatever is shown inside takes its colours.') + f'''<FrameLayout {android}
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:importantForAccessibility="noHideDescendants"
    android:theme="@style/Mascot.{name.capitalize()}">

    <ViewStub
        android:id="@+id/mascot_animated"
        android:layout_width="match_parent"
        android:layout_height="match_parent" />

    <ImageView
        android:id="@+id/mascot_still"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:scaleType="fitXY" />
</FrameLayout>
''')
    parts = ('body', 'dark', 'spot', 'light', 'tip')
    for i, folder in enumerate(('values', 'values-night')):
        colors = [(f'mascot_{name}_{part}', coat(name)[i][part]) for name in COATS for part in parts]
        lines = [f'<color name="{n}">#{t.upper()}</color>' for n, t in colors if not i or n.endswith('_body')]
        if not i:
            lines.append(f'<color name="mascot_shade">#{round(SHADE * 255):02X}{LIGHT["K"].upper()}</color>')
            lines = [f'<attr name="mascot{part.capitalize()}" format="color" />' for part in parts] + lines + ['<style name="Mascot" />']
            for name in COATS:
                lines += [f'<style name="Mascot.{name.capitalize()}">'] + [f'    <item name="mascot{part.capitalize()}">@color/mascot_{name}_{part}</item>' for part in parts] + ['</style>']
            for name, versions in arrays.items():
                lines += [f'<array name="{name}">'] + [f'    <item>{version}</item>' for version in versions] + ['</array>']
        (res / folder / 'mascot.xml').write_text(HEADER.format('The coats of the mascot; the arrays follow the order of MascotForm and of its markings.') + '<resources>\n' + ''.join(f'    {line}\n' for line in lines) + '</resources>\n')


if __name__ == '__main__':
    if sys.argv[1:2] == ['previews']:
        previews(Path(sys.argv[2]))
    else:
        resources(HERE.parent / 'app/src/main/res')
