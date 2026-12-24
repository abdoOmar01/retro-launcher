#!/usr/bin/env python3
"""Builds app/src/main/res/font/pocket_naskh.ttf from naskh.txt. Needs fontTools (pip install fonttools).

Letters are put together from a shape, its dots and its hamza, each on the pixel grid.
Run with --sheet out.png (needs Pillow) for a picture of every glyph.
"""
import sys
from pathlib import Path

from fontTools.feaLib.builder import addOpenTypeFeaturesFromString
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen

HERE = Path(__file__).parent
OUT = HERE.parents[1] / "app/src/main/res/font/pocket_naskh.ttf"
PIXEL = 64  # font units; 16 pixels to the em
EM = 16 * PIXEL
ASCENT, DESCENT = 13, 6  # pixels
FORMS = ("isol", "fina", "init", "medi")


def read_shapes(text):
    """name -> (width, {(x, y)}) with y = 0 on the baseline."""
    shapes, name, top, rows = {}, None, 0, []

    def end():
        if name is None:
            return
        width = len(rows[0])
        assert all(len(r) == width for r in rows), f"{name}: rows differ in width"
        assert name not in shapes, f"{name} is drawn twice"
        shapes[name] = (width, {(x, top - i) for i, r in enumerate(rows) for x, c in enumerate(r) if c == "#"})

    for line in text.splitlines():
        if line.startswith("= "):
            end()
            _, name, top = line.split()
            top, rows = int(top), []
        elif name is not None and line.strip():
            assert set(line) <= {"#", "."}, line
            rows.append(line)
    end()
    return shapes


SHAPES = read_shapes((HERE / "naskh.txt").read_text())

# Where a mark goes when "the middle, one pixel clear of the letter" isn't right:
# (shape, side) -> (middle column, nearest row).
PLACES = {
    ("beh.isol", "above"): (6, 4), ("beh.fina", "above"): (6, 4),
    ("noon.isol", "above"): (5, 2), ("noon.fina", "above"): (5, 2),
    ("hah.isol", "below"): (6, -1), ("hah.fina", "below"): (6, -1),
    ("hah.init", "below"): (4, -2), ("hah.medi", "below"): (5, -2),
    ("feh.isol", "above"): (11, 7), ("feh.fina", "above"): (9, 6),
    ("qaf.isol", "above"): (8, 6), ("qaf.fina", "above"): (7, 6),
    ("sad.isol", "above"): (13, 6), ("sad.fina", "above"): (13, 6),
    ("sad.init", "above"): (8, 6), ("sad.medi", "above"): (8, 6),
    ("seen.isol", "above"): (11, 5), ("seen.fina", "above"): (11, 5),
    ("tah.isol", "above"): (8, 6), ("tah.init", "above"): (8, 6), ("tah.fina", "above"): (8, 6), ("tah.medi", "above"): (8, 6),
    ("ain.isol", "above"): (5, 7), ("yeh.isol", "above"): (8, 6), ("yeh.fina", "above"): (7, 4),
    ("reh.isol", "above"): (5, 5), ("reh.fina", "above"): (5, 5),
    ("dal.isol", "above"): (4, 7), ("dal.fina", "above"): (4, 7),
}


def put(shape, mark, side):
    """The pixels of [mark] placed above or below [shape]."""
    width, pixels = SHAPES[shape]
    mark_width, mark_pixels = SHAPES[mark]
    ys = [y for _, y in mark_pixels]
    if (shape, side) in PLACES:
        middle, row = PLACES[shape, side]
        left = middle - mark_width // 2
    else:
        left = (width - mark_width) // 2
        under = [y for x, y in pixels if left - 1 <= x <= left + mark_width]
        row = max(under) + 2 if side == "above" else min(under) - 2
    dy = row - min(ys) if side == "above" else row - max(ys)
    return {(x + left, y + dy) for x, y in mark_pixels}


# Letter -> its shape (or one for each form), then its marks.
LETTERS = {}


def letter(char, shape, *marks, forms=FORMS):
    LETTERS[char] = {f: (shape if isinstance(shape, str) else shape[f], marks) for f in forms}


TWO = ("isol", "fina")
NOON = dict(isol="noon", fina="noon", init="beh", medi="beh")
YEH = dict(isol="yeh", fina="yeh", init="beh", medi="beh")
QAF = dict(isol="qaf", fina="qaf", init="feh", medi="feh")
KEHEH = dict(isol="keheh", fina="keheh", init="kaf", medi="kaf")

letter("ا", "alef", forms=TWO)
letter("أ", "alefshort", ("smallhamza", "above"), forms=TWO)
letter("إ", "alef", ("smallhamza", "below"), forms=TWO)
letter("آ", "alefshort", ("madda", "above"), forms=TWO)
letter("ٱ", "alefshort", ("wasla", "above"), forms=TWO)
letter("ب", "beh", ("dot", "below"))
letter("پ", "beh", ("dots3down", "below"))
letter("ت", "beh", ("dots2", "above"))
letter("ث", "beh", ("dots3", "above"))
letter("ج", "hah", ("dot", "below"))
letter("چ", "hah", ("dots3small", "below"))
letter("ح", "hah")
letter("خ", "hah", ("dot", "above"))
letter("د", "dal", forms=TWO)
letter("ذ", "dal", ("dot", "above"), forms=TWO)
letter("ر", "reh", forms=TWO)
letter("ز", "reh", ("dot", "above"), forms=TWO)
letter("ژ", "reh", ("dots3", "above"), forms=TWO)
letter("س", "seen")
letter("ش", "seen", ("dots3", "above"))
letter("ص", "sad")
letter("ض", "sad", ("dot", "above"))
letter("ط", "tah")
letter("ظ", "tah", ("dot", "above"))
letter("ع", "ain")
letter("غ", "ain", ("dot", "above"))
letter("ف", "feh", ("dot", "above"))
letter("ق", QAF, ("dots2", "above"))
letter("ك", "kaf")
letter("ک", KEHEH)
letter("گ", KEHEH, ("gafbar", "gaf"))
letter("ل", "lam")
letter("م", "meem")
letter("ن", NOON, ("dot", "above"))
letter("ه", "heh")
letter("ة", "heh", ("dots2", "above"), forms=TWO)
letter("و", "waw", forms=TWO)
letter("ؤ", "waw", ("smallhamza", "above"), forms=TWO)
letter("ى", YEH)
letter("ي", YEH, ("dots2", "below"))
letter("ئ", YEH, ("smallhamza", "above"))
letter("ء", "hamza", forms=("isol",))
# Persian yeh has its dots only where another letter follows.
letter("ی", YEH)
for f in ("init", "medi"):
    LETTERS["ی"][f] = LETTERS["ي"][f]

PLAIN = {
    "ـ": "tatweel", "،": "comma-ar", "؛": "semicolon-ar", "؟": "question-ar", "٪": "percent-ar", "٫": "decimal-ar", "٬": "thousands-ar",
}
DIGITS = ["zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine"]
for i, d in enumerate(DIGITS):
    PLAIN[chr(0x660 + i)] = f"{d}-ar"
    PLAIN[chr(0x6F0 + i)] = f"{d}-fa" if d in ("four", "five", "six") else f"{d}-ar"

# Vowel signs: over the letter, or under it.
ABOVE = {"َ": "fatha", "ُ": "damma", "ْ": "sukun", "ّ": "shadda", "ً": "fathatan", "ٌ": "dammatan", "ٰ": "dagger"}
BELOW = {"ِ": "fatha", "ٍ": "fathatan"}
SPACES = {" ": 5, "\u00a0": 5, "\u200c": 0, "\u200d": 0, "\u200e": 0, "\u200f": 0, "\u061c": 0}


def compose(shape, marks):
    width, pixels = SHAPES[shape]
    pixels = set(pixels)
    for mark, side in marks:
        if side == "gaf":  # A second bar along the arm of kaf.
            dx = 3 if shape.startswith("keheh") else -2
            pixels |= {(x + dx + 2, y + 12) for x, y in SHAPES[mark][1]}
        else:
            pixels |= put(shape, mark, side)
    return width, pixels


def outline(pixels):
    """The edges of the pixels as closed loops, clockwise around what is filled, as TrueType wants."""
    edges = {}
    for x, y in pixels:
        for beside, a, b in (
            ((x, y + 1), (x, y + 1), (x + 1, y + 1)), ((x + 1, y), (x + 1, y + 1), (x + 1, y)),
            ((x, y - 1), (x + 1, y), (x, y)), ((x - 1, y), (x, y), (x, y + 1)),
        ):
            if beside not in pixels:
                edges.setdefault(a, []).append(b)
    loops = []
    while edges:
        start = min(edges)
        loop, at, came = [], start, None
        while True:
            ways = edges[at]
            # Where two pixels touch at a corner, turn right: each keeps its own outline.
            right = came and (at[0] + came[1], at[1] - came[0])
            to = right if right in ways else ways[0]
            ways.remove(to)
            if not ways:
                del edges[at]
            step = (to[0] - at[0], to[1] - at[1])
            if step != came:
                loop.append(at)
            at, came = to, step
            if at == start:
                break
        loops.append(loop)
    return loops


def glyph(pixels):
    pen = TTGlyphPen(None)
    for loop in outline(pixels):
        pen.moveTo((loop[0][0] * PIXEL, loop[0][1] * PIXEL))
        for x, y in loop[1:]:
            pen.lineTo((x * PIXEL, y * PIXEL))
        pen.closePath()
    return pen.glyph()


def collect():
    """glyph name -> (width, pixels), char code -> glyph name, bases, marks and the forms to swap."""
    glyphs, cmap, bases, swaps = {}, {}, [], {"fina": [], "init": [], "medi": []}
    for char, forms in LETTERS.items():
        name = f"uni{ord(char):04X}"
        cmap[ord(char)] = name
        for form, (shape, marks) in forms.items():
            full = name if form == "isol" else f"{name}.{form}"
            glyphs[full] = compose(f"{shape}.{form}", marks)
            bases.append(full)
            if form != "isol":
                swaps[form].append((name, full))
    ligatures = []
    for alef, marks in {"ا": (), "أ": (("smallhamza", "above"),), "إ": (("smallhamza", "below"),), "آ": (("madda", "above"),)}.items():
        code = f"uni{ord(alef):04X}"
        for form, lam in (("isol", "uni0644.init"), ("fina", "uni0644.medi")):
            full = f"uni0644_{code}" + ("" if form == "isol" else ".fina")
            width, pixels = SHAPES[f"lamalef.{form}"]
            for mark, side in marks:
                mark_width, mark_pixels = SHAPES[mark]
                height = max(y for _, y in mark_pixels) - min(y for _, y in mark_pixels) + 1
                top = 11 + height if side == "above" else -2
                shift = top - max(y for _, y in mark_pixels)
                left = 0 if side == "above" else 3
                pixels = pixels | {(x + left, y + shift) for x, y in mark_pixels}
            glyphs[full] = (width, pixels)
            bases.append(full)
            ligatures.append((lam, f"{code}.fina", full))
    for char, shape in PLAIN.items():
        name = f"uni{ord(char):04X}"
        cmap[ord(char)] = name
        glyphs[name] = SHAPES[shape]
    marks = {}
    for side, signs in (("above", ABOVE), ("below", BELOW)):
        for char, shape in signs.items():
            name = f"uni{ord(char):04X}"
            cmap[ord(char)] = name
            pixels = SHAPES[shape][1]
            floor = min(y for _, y in pixels)
            glyphs[name] = (0, {(x, y - floor) for x, y in pixels})
            marks[name] = (side, SHAPES[shape][0], max(y for _, y in pixels) - floor + 1)
    for char, width in SPACES.items():
        name = "space" if char == " " else f"uni{ord(char):04X}"
        cmap[ord(char)] = name
        glyphs[name] = (width, set())
    return glyphs, cmap, bases, marks, swaps, ligatures


def features(glyphs, bases, marks, swaps, ligatures):
    at = lambda x, y: f"<anchor {round(x * PIXEL)} {round(y * PIXEL)}>"
    fea = ["languagesystem DFLT dflt;", "languagesystem arab dflt;"]
    fea.append("table GDEF { GlyphClassDef [%s], , [%s], ; } GDEF;" % (" ".join(bases), " ".join(marks)))
    for form, pairs in swaps.items():
        fea.append("feature %s { %s } %s;" % (form, " ".join(f"sub {a} by {b};" for a, b in pairs), form))
    fea.append("feature rlig { lookupflag IgnoreMarks; %s } rlig;" % " ".join(f"sub {a} {b} by {c};" for a, b, c in ligatures))
    for name, (side, width, height) in marks.items():
        fea.append(f"markClass {name} {at(width / 2, 0 if side == 'above' else height)} @{side};")
    fea.append("feature mark {")
    for b in bases:
        width, pixels = glyphs[b]
        ys = [y for _, y in pixels]
        fea.append(f"  pos base {b} {at(width // 2, max(ys) + 2)} mark @above {at(width // 2, min(min(ys), 0) - 1)} mark @below;")
    fea.append("} mark;")
    fea.append("feature mkmk {")
    for name, (side, width, height) in marks.items():
        fea.append(f"  pos mark {name} {at(width / 2, height + 1 if side == 'above' else -1)} mark @{side};")
    fea.append("} mkmk;")
    return "\n".join(fea)


def build(path):
    glyphs, cmap, bases, marks, swaps, ligatures = collect()
    order = [".notdef"] + list(glyphs)
    box = {(x, y) for x in range(1, 7) for y in range(0, 8)} - {(x, y) for x in range(2, 6) for y in range(1, 7)}
    drawn = {".notdef": (8, box), **glyphs}
    fb = FontBuilder(EM, isTTF=True)
    fb.setupGlyphOrder(order)
    fb.setupCharacterMap(cmap)
    fb.setupGlyf({n: glyph(drawn[n][1]) for n in order})
    fb.setupHorizontalMetrics({n: (drawn[n][0] * PIXEL, min((x for x, _ in drawn[n][1]), default=0) * PIXEL) for n in order})
    fb.setupHorizontalHeader(ascent=ASCENT * PIXEL, descent=-DESCENT * PIXEL)
    fb.setupNameTable({"familyName": "Pocket Naskh", "styleName": "Regular", "fullName": "Pocket Naskh", "psName": "PocketNaskh-Regular", "version": "Version 1.000"})
    fb.setupOS2(sTypoAscender=ASCENT * PIXEL, sTypoDescender=-DESCENT * PIXEL, usWinAscent=17 * PIXEL, usWinDescent=9 * PIXEL)
    fb.setupPost()
    addOpenTypeFeaturesFromString(fb.font, features(glyphs, bases, marks, swaps, ligatures))
    # The same shapes give the same file, whenever it is built.
    fb.font["head"].created = fb.font["head"].modified = 0
    fb.font.recalcTimestamp = False
    fb.save(path)
    print(f"{path}: {len(order)} glyphs, {path.stat().st_size} bytes")


def sheet(path):
    from PIL import Image, ImageDraw
    glyphs = {n: g for n, g in collect()[0].items() if g[1]}
    cell, scale, columns = 24, 4, 16
    rows = -(-len(glyphs) // columns)
    image = Image.new("RGB", (columns * cell * scale, rows * 28 * scale), "white")
    draw = ImageDraw.Draw(image)
    for i, (name, (width, pixels)) in enumerate(glyphs.items()):
        ox, oy = (i % columns) * cell + 2, (i // columns) * 28 + 18
        draw.rectangle([ox * scale, (oy + 1) * scale, (ox + width) * scale, (oy + 1) * scale], fill="#e04040")
        for x, y in pixels:
            draw.rectangle([(ox + x) * scale, (oy - y) * scale, (ox + x + 1) * scale - 1, (oy - y + 1) * scale - 1], fill="black")
    image.save(path)


if __name__ == "__main__":
    build(OUT)
    if "--sheet" in sys.argv:
        sheet(Path(sys.argv[sys.argv.index("--sheet") + 1]))
