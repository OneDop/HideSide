package com.hideside.app

import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

/** Copies a live AccessibilityNodeInfo tree into a NodeSnapshot (with size limits). */
object AndroidNodes {
    private const val MAX_DEPTH = 80
    private const val MAX_NODES = 4000

    fun snapshot(root: AccessibilityNodeInfo): NodeSnapshot = copy(root, 0, IntArray(1))

    private fun copy(node: AccessibilityNodeInfo, depth: Int, count: IntArray): NodeSnapshot {
        count[0]++
        val rect = Rect().also { node.getBoundsInScreen(it) }
        val children = if (depth >= MAX_DEPTH) emptyList() else buildList {
            for (i in 0 until node.childCount) {
                if (count[0] >= MAX_NODES) break
                val child = node.getChild(i) ?: continue
                add(copy(child, depth + 1, count))
            }
        }
        return NodeSnapshot(
            viewId = node.viewIdResourceName,
            className = node.className?.toString(),
            contentDesc = node.contentDescription?.toString(),
            text = node.text?.toString(),
            selected = node.isSelected,
            focused = node.isFocused,
            showingHint = node.isShowingHintText,
            visible = node.isVisibleToUser,
            bounds = Box(rect.left, rect.top, rect.right, rect.bottom),
            children = children,
        )
    }
}

/**
 * Debug-build helper: prints Instagram's view tree to logcat (tag "HideSideDump") so you can find
 * the real view IDs on your Instagram version. Run: adb logcat -s HideSideDump
 */
object NodeDumper {
    private const val TAG = "HideSideDump"

    /** A cheap fingerprint of the current screen: the set of visible view IDs. */
    fun signature(root: NodeSnapshot): Int =
        root.visibleNodes().mapNotNull { it.shortId }.toSortedSet().hashCode()

    fun dump(root: NodeSnapshot) {
        Log.d(TAG, "===== Instagram screen =====")
        print(root, 0)
    }

    private fun print(node: NodeSnapshot, depth: Int) {
        if (!node.visible) return
        Log.d(TAG, "  ".repeat(depth) + describe(node))
        node.children.forEach { print(it, depth + 1) }
    }

    private fun describe(n: NodeSnapshot): String = buildString {
        append(n.shortId ?: "-")
        append(' ').append(n.className?.substringAfterLast('.') ?: "?")
        n.contentDesc?.takeIf { it.isNotBlank() }?.let { append(" desc='").append(it.take(40)).append('\'') }
        n.text?.takeIf { it.isNotBlank() }?.let { append(" text='").append(it.take(30)).append('\'') }
        if (n.selected) append(" [SELECTED]")
        if (n.focused) append(" [FOCUSED]")
        if (n.showingHint) append(" [HINT]")
        val b = n.bounds
        append(" [${b.left},${b.top},${b.right},${b.bottom}]")
    }
}
