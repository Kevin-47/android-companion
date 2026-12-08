package com.kevingeorge.androidcompanion

/**
 * Represents an entry in the local clipboard history ring buffer.
 * Author: kevingeorge
 */
data class ClipboardHistoryItem(
    val id: String,
    val text: String,
    val direction: SyncDirection,
    val timestamp: Long = System.currentTimeMillis()
) {
    enum class SyncDirection {
        FROM_PC,
        TO_PC
    }

    /** Extracts the first http/https URL in [text], or null if none is found. */
    fun extractFirstUrl(): String? = URL_REGEX.find(text)?.value

    val isUrl: Boolean
        get() = extractFirstUrl() != null

    companion object {
        private val URL_REGEX = Regex("""https?://[^\s<>"'\])]+""", RegexOption.IGNORE_CASE)
    }
}

/**
 * Bounded, deduplicating ring-buffer helper for clipboard history.
 * Author: kevingeorge
 */
object ClipboardHistoryBuffer {
    const val MAX_ITEMS = 25

    fun add(
        current: List<ClipboardHistoryItem>,
        item: ClipboardHistoryItem,
        maxItems: Int = MAX_ITEMS
    ): List<ClipboardHistoryItem> {
        if (item.text.isBlank()) return current
        val filtered = current.filterNot { it.text == item.text && it.direction == item.direction }
        return (listOf(item) + filtered).take(maxItems.coerceAtLeast(1))
    }
}
