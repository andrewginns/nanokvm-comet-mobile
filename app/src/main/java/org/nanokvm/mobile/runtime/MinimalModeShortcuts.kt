package org.nanokvm.mobile.runtime

/** One pair per approved Comet connection. A blank sequence disables just that transition. */
data class MinimalModeShortcuts(
    val enter: KeySequence,
    val exit: KeySequence,
) {
    companion object {
        val Default = MinimalModeShortcuts(
            enter = checkNotNull(KeySequence.parse("Ctrl+Shift+Space")),
            exit = checkNotNull(KeySequence.parse("Esc, Esc")),
        )
        val Disabled = MinimalModeShortcuts(KeySequence.Empty, KeySequence.Empty)
    }
}

/** Only named remote keys can be sent. No arbitrary text, commands or user-supplied delays. */
@ConsistentCopyVisibility
data class KeySequence private constructor(internal val chords: List<List<RemoteKey>>) {
    val label: String = chords.joinToString(", ") { keys -> keys.joinToString("+") { it.shortcutName() } }

    companion object {
        val Empty = KeySequence(emptyList())
        const val MAX_CHORDS = 4
        const val INTERVAL_MS = 180L

        private val modifiers = setOf(
            RemoteKey.Control, RemoteKey.Shift, RemoteKey.Alt, RemoteKey.Super,
            RemoteKey.RightControl, RemoteKey.RightShift, RemoteKey.RightAlt, RemoteKey.RightSuper,
        )
        private val names = buildMap {
            RemoteKey.entries.forEach { key ->
                put(key.shortcutName().lowercase(), key)
                put(key.name.lowercase(), key)
            }
            put("win", RemoteKey.Super)
            put("meta", RemoteKey.Super)
            put("cmd", RemoteKey.Super)
            put("return", RemoteKey.Enter)
        }

        fun parse(text: String): KeySequence? {
            if (text.length > 256) return null
            if (text.isBlank()) return Empty
            val parts = text.split(',')
            if (parts.size > MAX_CHORDS) return null
            val chords = parts.map { part ->
                val keys = part.split('+').map { names[it.trim().lowercase()] ?: return null }
                if (keys.distinct().size != keys.size || keys.dropLast(1).any { it !in modifiers }) return null
                keys
            }
            return KeySequence(chords)
        }
    }
}

private fun RemoteKey.shortcutName() = when (this) {
    RemoteKey.Control -> "Ctrl"
    RemoteKey.Escape -> "Esc"
    else -> name.removePrefix("Digit")
}
