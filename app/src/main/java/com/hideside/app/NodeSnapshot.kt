package com.hideside.app

/** Screen rectangle in pixels (same coordinates as AccessibilityNodeInfo.getBoundsInScreen). */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val isEmpty: Boolean get() = width <= 0 || height <= 0
}

/**
 * A plain copy of one node of Instagram's view tree. Keeping detection on this type (instead of
 * AccessibilityNodeInfo) makes the rules unit-testable without a phone.
 */
data class NodeSnapshot(
    val viewId: String? = null,
    val className: String? = null,
    val contentDesc: String? = null,
    val text: String? = null,
    val selected: Boolean = false,
    val focused: Boolean = false,
    val showingHint: Boolean = false,
    val visible: Boolean = true,
    val bounds: Box = Box(0, 0, 0, 0),
    val children: List<NodeSnapshot> = emptyList(),
) {
    /** "feed_tab" for "com.instagram.android:id/feed_tab". */
    val shortId: String? get() = viewId?.let { it.substringAfter(":id/", it) }

    fun idIn(ids: Set<String>): Boolean = shortId?.let { it in ids } == true

    fun walk(): Sequence<NodeSnapshot> = sequence {
        yield(this@NodeSnapshot)
        for (child in children) yieldAll(child.walk())
    }

    /** Nodes the user can actually see on screen (a hidden node hides its whole subtree). */
    fun visibleNodes(): Sequence<NodeSnapshot> = sequence {
        if (!visible) return@sequence
        if (!bounds.isEmpty) yield(this@NodeSnapshot)
        for (child in children) yieldAll(child.visibleNodes())
    }

    fun selectedInSubtree(): Boolean = walk().any { it.selected }

    /** True when an input field holds text the user typed (not just its "Search" hint). */
    fun hasTypedText(): Boolean {
        val t = text?.trim()
        return !showingHint && !t.isNullOrEmpty() && !t.equals("search", ignoreCase = true)
    }
}
