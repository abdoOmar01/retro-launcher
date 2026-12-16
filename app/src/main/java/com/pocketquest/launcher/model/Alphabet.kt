package com.pocketquest.launcher.model

import java.text.Normalizer

/** Files apps under letters for the A–Z jump strip in ITEMS. */
object Alphabet {
    /** Stands for every app whose name starts with a digit or a symbol. */
    const val OTHER = '#'

    /**
     * The letter [label] is filed under: its first letter, capitalized and without accents
     * ("éclair" is under E). Letters of other scripts keep their own letter; anything that
     * is not a letter goes under [OTHER].
     */
    fun letterOf(label: String): Char {
        val first = label.trimStart().firstOrNull() ?: return OTHER
        if (!first.isLetter()) return OTHER
        val bare = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).first()
        return (if (bare.isLetter()) bare else first).uppercaseChar()
    }

    /**
     * Each letter with the index of the first app filed under it, in list order. A letter
     * that comes back later in the list (when the sort disagrees) keeps its first place.
     */
    fun index(apps: List<AppEntry>): List<Pair<Char, Int>> {
        val seen = HashSet<Char>()
        return buildList {
            apps.forEachIndexed { i, app ->
                val letter = letterOf(app.label)
                if (seen.add(letter)) add(letter to i)
            }
        }
    }
}
