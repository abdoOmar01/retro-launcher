# Pocket Naskh

The Arabic pixel font of Pocket Quest. Every letter is drawn by hand in `naskh.txt`, one character a
pixel, and copies no other font.

    pip install fonttools
    python3 tools/font/build.py

writes `app/src/main/res/font/pocket_naskh.ttf`, which is committed, so building the app needs no Python.
Add `--sheet glyphs.png` (needs Pillow) for a picture of every glyph.

- `naskh.txt` has the bare shapes: a letter's lone, end (`fina`), start (`init`) and middle (`medi`) form.
- `build.py` adds the dots and the hamza, and tells the font which form to use where.
- After adding a letter, add it to `DRAWN` in `ui/theme/Arabic.kt` too. `ArabicTest` checks that the two agree.
