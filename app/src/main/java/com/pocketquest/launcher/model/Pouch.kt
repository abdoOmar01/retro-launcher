package com.pocketquest.launcher.model

/** A folder in ITEMS. An app can be in several, and stays in the whole bag too. */
data class Pouch(val id: Int, val name: String, val keys: Set<String> = emptySet()) {
    /** What the buttons say; a pouch whose name was wiped still has one. */
    val displayName: String get() = name.trim().ifEmpty { "POUCH $id" }.uppercase()

    companion object {
        const val MAX_NAME = 12

        /** A new, unnamed pouch after [existing]. */
        fun next(existing: List<Pouch>, keys: Set<String> = emptySet()) = Pouch((existing.maxOfOrNull { it.id } ?: 0) + 1, "", keys)
    }
}
