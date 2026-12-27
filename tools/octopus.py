"""Bippo as an octopus: the same mascot in another shape. Drawn here by hand, on the grid and with the objects of mascot.py.

C is the body and c the tips of the tentacles, which are body too unless the marking colours them. I is ink.
Rules: at least two tentacles on the ground in every pose, except mid-jump; with something in front of it, it stands one pixel
further back, on the edge of the grass, like the other shape; objects move but never change shape,
except the burger, which gets eaten; nothing covers the eyes.
"""
HEAD = '''
.....CCCCCCC.....
....CCCCCCCCC....
...CCCCCCCCCCC...
...CCCCCCCCCCC...
...CCCCCCCCCCC...
...CCCCCCCCCCC...
....CCCCCCCCC....'''
LEGS = '''
...CCCCCCCCCCC...
..CCCCCCCCCCCCC..
.CCCCCCCCCCCCCCC.
.ccc.ccc.ccc.ccc.
.cc..cc...cc..cc.'''
# The tips curled inwards: alternated with the others, it taps its feet.
LEGS_CURLED = LEGS.replace('.cc..cc...cc..cc.', '..cc..cc.cc..cc..')
LEGS_GREETING = '''
.CCCCCCCCCCCC....
..CCCCCCCCCCCCC..
....CCCCCCCCCCCC.
....ccc.ccc.cccc.
....cc...cc...cc.'''
LEGS_PARTY = '''
.CCCCCCCCCCCCCCC.
..CCCCCCCCCCCCC..
...CCCCCCCCCCC...
...ccc.ccc.ccc...
...cc...c...cc...'''
# Two steps, the body one pixel up on the tentacles that push: first and third in the air, then second and fourth.
STEPS = ('''
...CCCCCCCCCCC...
..CCCCCCCCCCCCC..
.CCCCCCCCCCCCCCC.
.ccc.CCC.ccc.CCC.
.cc..ccc.cc..ccc.
.....cc......cc..''', '''
...CCCCCCCCCCC...
..CCCCCCCCCCCCC..
.CCCCCCCCCCCCCCC.
.CCC.ccc.CCC.ccc.
.ccc.cc..ccc.cc..
.cc......cc......''')
LYING = '''
....CCCCC........
..CCCCCCCCC......
.CCCCCCCCCCC.....
.CCCCCCCCCCC.....
.CCCCCCCCCCCC....
.CCCCCCCCCCCCC...
CCCCCCCCCCCCCC.cc
ccc.ccc.CCCCCCCcc'''
# The waving tentacle: at rest, up, down.
WAVES = ('cc.\ncc.\nCCC', 'cc.\ncc.\n.C.\n.C.\n.CC', 'cc.\nccC\nC..')
MUG = '..YYYY\nYYYYYY\nY.YYYY\nYYYYYY\n..YYYY'
GLASS = 'HHHH\nYYYY\nYYYY\nYYYY\nYYYY'
CUP = 'HHHHH\n.TTT.\n.HHH.\n.TTT.\n.TTT.'
PUFFS = ('..I\n.II', '..II\nIIII\n.III', '..I..\nI...I\n.....\n.I.I')
TOP = 2  # the row of the top of its head, when it stands
BEHIND = {'ball', 'book', 'coffee', 'game', 'drawing', 'guitar', 'bubbles'}  # where it stands one pixel further back than the object


def put(drawing, x0=0, y0=0):
    return {(x0 + x, y0 + y): c for y, row in enumerate(drawing.strip('\n').split('\n')) for x, c in enumerate(row) if c != '.'}


def standing(legs=LEGS, center=7, eyes='open', bob=0):
    """Eyes: open, shut, high, which is shut one row further up to make room for whatever is at its mouth, or smiling: one
    arch each, as on the other shape, one column further out and one row further up, where the head is wide enough for them."""
    pixels = put(legs, center - 8, TOP + 7) | put(HEAD, center - 8, TOP + bob)
    y = TOP + bob + (6 if eyes == 'shut' else 5)
    shape = dict(open=((2, 0), (2, 1)), smiling=((3, -1), (2, 0), (4, 0))).get(eyes, ((2, 0), (3, 0)))
    return pixels | {(center + side * x, y + down): 'K' for side in (-1, 1) for x, down in shape}


def behind(legs=LEGS, eyes='open'):
    return {(x, y - 1): c for (x, y), c in standing(legs, eyes=eyes).items()}


def taps(n):
    return LEGS_CURLED if n % 2 else LEGS


def held(pixels, colors, x0=1):
    """An object, taken from a pose of the other shape."""
    return {(x + x0, y): c for (x, y), c in pixels.items() if c in colors}


def greeting(n):
    x, y = 0, (6, 4, 7, 6)[n]
    return standing(LEGS_GREETING, 8, 'shut' if n == 3 else 'open') | put(WAVES[n % 3], x, y)


def work(n, other):
    pixels = standing(eyes='shut' if n == 2 else 'open')
    if n == 1:
        pixels = {p: c for p, c in pixels.items() if p[1] < 12 or p[0] < 11} | put('...c\n..cc\nccc.', 12, 10)
    helmet = {(x, y - 1): c for (x, y), c in held(other[0], 'Y').items()}
    return pixels | helmet | held(other[0], 'NH')


def coffee(n):
    return behind(eyes='high' if n else 'open') | put(MUG, *((1, 9), (2, 8), (3, 8))[n])


def drink(n):
    """Feet on the ground, as when it walks in and off again: lifted, the glass would leave it in mid-air."""
    return standing(eyes='high' if n else 'open') | put(GLASS, *((3, 9), (4, 8), (5, 8))[n])


def walk(n):
    """Towards the left, where it looks."""
    up = n % 2
    pixels = put(STEPS[n // 2], -1, TOP + 6) if up else put(LEGS, -1, TOP + 7)
    pixels |= put(HEAD, -1, TOP - up)
    return pixels | {(x, y - up): 'K' for x in (4, 8) for y in (7, 8)}


def lunch(n, burgers):
    """Bite, chew, bite, chew, sip: the burger goes to its mouth, the cup stays whole and only the straw bends."""
    burger = '\n'.join(burgers[(0, 0, 1, 1, 1, 2, 2, 2)[n]])
    pixels = standing(eyes='open' if n in (0, 2, 5) else 'high') | put(burger, *{1: (1, 8), 4: (3, 8)}.get(n, (1, 9)))
    if n == 7:
        return pixels | put(CUP, 8, 9) | put('TTTT', 7, 8) | put('c\nc', 13, 10)
    return pixels | put(CUP, 11, 9) | put('T\nT', 13, 7) | put('c\nc\nc', 15, 10)


def book(n, other):
    volume = {(x, y): c for (x, y), c in held(other[n], 'YHK').items() if c != 'K' or y > 8}
    # The page being turned goes between the eyes.
    return behind(taps(n), eyes='shut' if n == 4 else 'open') | {(6 if n == 2 and y < 9 else x, y): c for (x, y), c in volume.items()}


def screen(n, other):
    """The console and the drawing: large, so the tentacles stay wide."""
    return behind(eyes='shut' if n == 5 or other[n].get((3, 7)) == 'K' else 'open') | {
        p: c for p, c in held(other[n], 'YHK').items() if c != 'K' or p[1] > 8}


def headphones(n):
    bob = 1 if n in (1, 2) else 0
    band = '...YYYYYYY\n..Y.......Y\n.Y.........Y\nYY.........YY\nYY.........YY\nYY.........YY'
    return standing(LEGS_CURLED if n == 2 else LEGS, eyes='shut' if n == 2 else 'open', bob=bob) | put(band, 1, 2 + bob)


def guitar(n, other):
    """It taps the beat with its feet. The guitar stays where it is: one row up, its neck would touch an eye."""
    played = {p: c for p, c in held(other[0], 'BMK').items() if c != 'K' or p[1] > 8}
    return behind(taps(n), eyes='shut' if n == 3 else 'open') | played | held(other[n], 'A', 0)


def bubbles(n, other):
    """Wand and bubbles are where the other shape has them, on the right: there is no tail to move out of the way."""
    eyes = 'high' if 0 < n < 4 else 'shut' if n == 6 else 'open'
    return behind(taps(n) if n > 3 else LEGS, eyes) | held(other[n], 'YUW', 0)


def party(n):
    pixels = standing(LEGS_PARTY, 8, 'smiling') | put('cc\ncc\nCCC', 0, 6) | put('.cc\n.cc\nCCC', 14, 6)
    return {(x, y - n): c for (x, y), c in pixels.items()}


def lying(n=0, angry=False):
    rows = LYING.strip('\n').split('\n')
    if n == 1:
        rows[:2] = '.', '...CCCCCCC'
    elif n == 2:
        rows[6:] = 'CCCCCCCCCCCCCC', 'ccc.ccc.CCCCCCccc'
    eyes = ((3, 10), (4, 11), (8, 11), (9, 10)) if angry else ((3, 11), (4, 11), (8, 11), (9, 11))
    return put('\n'.join(rows), 0, 6) | dict.fromkeys(eyes, 'K')


def annoyed(n, other):
    """The dirty look, the pulsing anger mark, and then a puff of ink."""
    pixels = lying(angry=True) | held(other[min(n, 2)], 'R')
    return pixels | put(PUFFS[n - 3], *((14, 9), (14, 8), (14, 7))[n - 3]) if n > 2 else pixels


def poses(other, burgers):
    """The states of the [other] shape, with the same number of frames, plus the ink."""
    result = dict(
        greeting=[greeting(n) for n in range(4)],
        work=[work(n, other['work']) for n in range(3)],
        ball=[behind(taps(n)) | held(other['ball'][n], 'YH', -1) for n in range(4)],
        book=[book(n, other['book']) for n in range(5)],
        coffee=[coffee(n) for n in range(3)],
        game=[screen(n, other['game']) for n in range(6)],
        drawing=[screen(n, other['drawing']) for n in range(6)],
        headphones=[headphones(n) for n in range(4)],
        guitar=[guitar(n, other['guitar']) for n in range(4)],
        bubbles=[bubbles(n, other['bubbles']) for n in range(7)],
        party=[party(n) for n in range(3)],
        night=[lying(n) | held(other['night'][n], 'Y') for n in range(3)],
        sleep=[lying(n) for n in range(3)],
        annoyed=[annoyed(n, other['annoyed']) for n in range(6)],
        lunch=[lunch(n, burgers) for n in range(8)],
        walk=[walk(n) for n in range(4)],
        drink=[drink(n) for n in range(3)],
    )
    result['walk_right'] = [mirror(pixels) for pixels in result['walk']]
    check(result)
    return {state: result[state] for state in other}


def mirror(pixels):
    """Walking towards the right."""
    return {(18 - x, y): c for (x, y), c in pixels.items()}


def check(result):
    for state, frames in result.items():
        for n, pixels in enumerate(frames):
            assert all(0 <= x < 19 and 0 <= y < 14 for x, y in pixels), f'{state} {n} leaves the grid'
            ground = {x for (x, y), c in pixels.items() if y == 13 - (state in BEHIND) and c in 'Cc'}
            assert state == 'party' and n or sum(x - 1 not in ground for x in ground) >= 2, f'{state} {n} floats'


def markings(state, frames):
    """The pixels of each marking on every pose, hanging from the head: it moves with it."""
    if state == 'walk_right':
        marks = markings('walk', [mirror(pixels) for pixels in frames])
        return [{name: {(18 - x, y) for x, y in pixels} for name, pixels in kinds.items()} for kinds in marks]
    result = []
    for n, pixels in enumerate(frames):
        if state in ('night', 'sleep', 'annoyed'):
            patches = put('.......XX\n.XX....XXX\n.XX.....XX\n\n...........XX\n............XX', 0, 7)
            mask = put('..XXXXXXX\n.XXXXXXXXX\n.XXXXXXXXX\n..XXXXXXX', 1, 9)
        else:
            center = 8 if state in ('greeting', 'party') else 7
            top = TOP - (state in BEHIND) + (n in (1, 2) if state == 'headphones' else -n if state == 'party' else -(n % 2) if state == 'walk' else 0)
            patches = put('.......XX\n.......XXX\nXX......XX\nXX\n\n\n\n..XX\n.XXX.....XX\n.........XX', center - 5, top + 1)
            mask = put('XXXXXXX\nXXXXXXX\nXXXXXXX\n.XXXXX', center - 3 - (state == 'walk'), top + 4)
            if state == 'party':
                # The smiling eyes are further apart: the mask widens around them.
                mask = put('XXXXXXXXX\nXXXXXXXXX\n.XXXXXXX\n..XXXXX', center - 4, top + 4)
        body = {p for p, c in pixels.items() if c in 'Cc'}
        result.append(dict(plain=set(), tips={p for p in body if pixels[p] == 'c'}, patches=body & set(patches), mask=body & set(mask)))
    return result
