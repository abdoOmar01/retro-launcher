package com.pocketquest.launcher.pixel

/**
 * A small hand-drawn sprite: rows of characters, each mapped to a color by [colors].
 * '.' (or any unmapped character) is transparent.
 */
class Sprite(val width: Int, val height: Int, rows: List<String>, colors: Map<Char, Long>) {
    /** ARGB per pixel, row by row; 0 means transparent. */
    val pixels: IntArray = IntArray(width * height).also { out ->
        rows.forEachIndexed { y, row ->
            if (y < height) row.take(width).forEachIndexed { x, ch -> colors[ch]?.let { out[y * width + x] = it.toInt() } }
        }
    }
}

private const val K = 0xFF080820

private fun sprite16(colors: Map<Char, Long>, vararg rows: String) = Sprite(16, 16, rows.toList(), colors + ('k' to K))

/** Sprites for the cursor, spells and HUD. App icons come from the real apps instead. */
object Sprites {
    /** A white glove with a red cuff, pointing right. */
    val hand = Sprite(
        13, 11,
        listOf(
            "...kkkk", ".kkkwwwkkkkk", "krkwwwwwwwwwk", "krkwwwwwwwwgk", "krkwwwwkkkkk", "krkwwwkwwwk",
            "krkwwwwkkk", "krkwwwkwwwk", "kskgwwwkkk", ".kkkggggk", "....kkkk",
        ),
        mapOf('k' to K, 'w' to 0xFFF8F8F8, 'g' to 0xFFA8B0C8, 'r' to 0xFFE04040, 's' to 0xFF962030),
    )

    val arrowUp = Sprite(7, 4, listOf("...g", "..ggg", ".ggggg", "ggggggg"), mapOf('g' to 0xFFF8D030))
    val arrowDown = Sprite(7, 4, listOf("ggggggg", ".ggggg", "..ggg", "...g"), mapOf('g' to 0xFFF8D030))

    private fun control(vararg rows: String) = Sprite(7, 8, rows.toList(), mapOf('g' to 0xFFF8D030))
    val play = control("gg", "gggg", "ggggg", "ggggggg", "ggggggg", "ggggg", "gggg", "gg")
    val pause = control("ggg.ggg", "ggg.ggg", "ggg.ggg", "ggg.ggg", "ggg.ggg", "ggg.ggg", "ggg.ggg", "ggg.ggg")
    val next = control("g....gg", "gg...gg", "ggg..gg", "gggg.gg", "gggg.gg", "ggg..gg", "gg...gg", "g....gg")
    val previous = control("gg....g", "gg...gg", "gg..ggg", "gg.gggg", "gg.gggg", "gg..ggg", "gg...gg", "gg....g")

    val lute = sprite16(
        mapOf('a' to 0xFFE07028, 'b' to 0xFFF8A040, 'd' to 0xFF8A4A18, 'w' to 0xFFF8F0A0),
        "............kkk", "...........kddwk", "...........kdddk", "..........kddkk", ".........kddk", "........kddk",
        "....kkkkddk", "..kkbbbbdk", ".kbbbbbdbbk", ".kbaaakkbbk", "kbaaakddkabk", "kbaaakddkabk", "kbaaaakkaabk",
        ".kbaaaaaabk", "..kbbaabbk", "...kkkkkk",
    )

    val calendar = sprite16(
        mapOf('a' to 0xFFE04040, 'b' to 0xFFF8F8F8, 'c' to 0xFFE04040),
        "", "...kk.....kk", ".kkkkkkkkkkkkkk", ".kaaaaaaaaaaaak", ".kaaaaaaaaaaaak", ".kkkkkkkkkkkkkk",
        ".kbbbbbbbbbbbbk", ".kbkbkbkbkbkbbk", ".kbbbbbbbbbbbbk", ".kbkbkbkbkbcbbk", ".kbbbbbbbbbbbbk",
        ".kbkbkbkbkbkbbk", ".kbbbbbbbbbbbbk", ".kkkkkkkkkkkkkk",
    )

    /** The potion of the app's logo (ic_launcher_foreground.xml), smaller. */
    val potion = sprite16(
        mapOf(
            'a' to 0xFF58A8F8, 'b' to 0xFFA8D8FF, 'c' to 0xFF2C64D8, 'g' to 0xFF3A56B8,
            'o' to 0xFFC87830, 'd' to 0xFF8A4A18, 'w' to 0xFFF8F8F8,
        ),
        "......kkkk", "......kodk", ".....kkkkkk", ".....kwbggk", ".....kkkkkk", "......kwgk", ".....kwbggk",
        "....kwbggggk", "...kwbggggggk", "..kbbbbbbbbbbk", "..kwbaaaaaaack", "..kwaaawaaacck", "..kbaaaaaaacck",
        "...kaabaaacck", "....kaaacccck", ".....kkkkkkk",
    )

    val light = sprite16(
        mapOf('a' to 0xFFF8D030, 'b' to 0xFFFFF0A0, 'c' to 0xFF586078),
        "", "....kkkkkkk", "...kbbbbbbbk", "...kbaaaaabk", "....kaaaaak", ".....kaaak", ".....kcack",
        ".....kcck", ".....kcck", ".....kcck", ".....kcck", ".....kkkk",
    )

    val alarm = sprite16(
        mapOf('a' to 0xFFE04040, 'b' to 0xFFF8F8F8),
        "", ".kk........kk", "kaak.kkkk.kaak", "kaakkbbbbkkaak", ".kkbbbbkbbbkk", "..kbbbbkbbbbk",
        ".kbbbbbkbbbbbk", ".kbbbbbkkkbbbk", ".kbbbbbbbbbbbk", "..kbbbbbbbbbk", "...kbbbbbbbk",
        "....kkkkkkk", "...kk.....kk",
    )

    val camera = sprite16(
        mapOf('a' to 0xFF687090, 'b' to 0xFFB8C0D8, 'c' to 0xFF58A8F8, 'd' to 0xFFE04040),
        "", "", ".....kkkk", "....kbbbbk..kk", ".kkkkkkkkkkkddk", ".kaaaaaaaaaaaak", ".kaaaakkkkaaaak",
        ".kaaakbbbbkaaak", ".kaaakbccbkaaak", ".kaaakbccbkaaak", ".kaaakbbbbkaaak", ".kaaaakkkkaaaak",
        ".kaaaaaaaaaaaak", ".kkkkkkkkkkkkkk",
    )

    val orb = sprite16(
        mapOf('a' to 0xFF8848D0, 'b' to 0xFFC890F8, 'c' to 0xFFF8F8F8, 'd' to 0xFFB08818),
        "", ".....kkkkk", "...kkbbaaakk", "..kbccbaaaaak", "..kbcbaaaaaak", ".kbbaaaaaaaaak", ".kaaaaaaaaaaak",
        ".kaaaaaaaaaaak", "..kaaaaaaaaak", "..kaaaaaaaaak", "...kkaaaaakk", "....kdddddk", "...kdddddddk", "...kkkkkkkkk",
    )

    val phone = sprite16(
        mapOf('a' to 0xFF40C060, 'b' to 0xFFA8E8F8, 'c' to 0xFFF8F8F8),
        "", "....kkkkkkkk", "...kaaaaaaaak", "...kakkkkkkak", "...kakbbbbkak", "...kakbccbkak", "...kakbbbbkak",
        "...kakbbbbkak", "...kakbbbbkak", "...kakkkkkkak", "...kaaaaaaaak", "...kaaakkaaak", "...kaaakkaaak",
        "...kaaaaaaaak", "....kkkkkkkk",
    )

    /** A sealed letter: stands in for a sender that has no icon in ITEMS. */
    val letter = sprite16(
        mapOf('p' to 0xFFF8F0D0, 's' to 0xFFC8A060, 'r' to 0xFFE04040),
        "", "", "kkkkkkkkkkkkkkkk", "ksppppppppppppsk", "kpsppppppppppspk",
        "kppsppppppppsppk", "kpppsppppppspppk", "kppppsprrpsppppk", "kpppppsrrspppppk", "kppppsprrpsppppk",
        "kpppsppppppspppk", "kppsppppppppsppk", "kpsppppppppppspk", "kkkkkkkkkkkkkkkk",
    )

    /** A rolled scroll: stands in for a skill (app shortcut) whose icon hasn't loaded. */
    val scroll = sprite16(
        mapOf('p' to 0xFFF0D8A0, 's' to 0xFFC8A060, 'r' to 0xFFE04040),
        "", ".kkkkkkkkkkkkkk", "kssssssssssssssk", ".kkkkkkkkkkkkkk", "..kppppppppppk", "..kpkkkkkkkppk",
        "..kppppppppppk", "..kpkkkkkppppk", "..kppppppppppk", "..kpkkkkkkkppk", "..kppppppprrpk",
        "..kpkkkkpprrpk", ".kkkkkkkkkkkkkk", "kssssssssssssssk", ".kkkkkkkkkkkkkk",
    )
}
