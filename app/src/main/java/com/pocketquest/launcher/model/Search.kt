package com.pocketquest.launcher.model

import java.text.Normalizer
import java.util.Locale

/**
 * FIND ITEM matching. Best matches come first: the name starts with the query, then a later
 * word does, then the query is the words' initials ("gm" finds "Google Maps"), then the name
 * merely contains it. Case and accents are ignored. Equal matches keep the bag's A–Z order.
 */
object Search {
    private const val PREFIX = 0
    private const val WORD = 1
    private const val INITIALS = 2
    private const val CONTAINS = 3

    private val marks = Regex("\\p{Mn}+")
    private val separators = Regex("[^\\p{L}\\p{N}]+")

    fun rank(apps: List<AppEntry>, query: String): List<AppEntry> {
        val q = normalize(query)
        if (q.isEmpty()) return apps
        return apps
            .mapNotNull { app -> score(normalize(app.label), q)?.let { app to it } }
            .sortedBy { it.second } // stable: ties stay in A–Z order
            .map { it.first }
    }

    /** How well [label] matches [query], both already [normalize]d; lower is better, null is no match. */
    fun score(label: String, query: String): Int? {
        if (query.isEmpty()) return CONTAINS
        if (label.startsWith(query)) return PREFIX
        val words = label.split(separators).filter { it.isNotEmpty() }
        if (words.drop(1).any { it.startsWith(query) }) return WORD
        if (query.length >= 2 && words.size >= 2 && words.joinToString("") { it.take(1) }.startsWith(query)) return INITIALS
        if (label.contains(query)) return CONTAINS
        // "whatsapp" still finds "Whats App", and "w app" finds "WhatsApp".
        val bareQuery = query.replace(separators, "")
        if (bareQuery.isNotEmpty() && label.replace(separators, "").contains(bareQuery)) return CONTAINS
        return null
    }

    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "").lowercase(Locale.ROOT).trim()
}
