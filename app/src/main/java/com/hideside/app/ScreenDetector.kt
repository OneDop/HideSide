package com.hideside.app

enum class Tab { HOME, SEARCH, REELS, DIRECT, PROFILE }

enum class BlockTarget { NONE, HOME_FEED, REELS_TAB, EXPLORE, REELS_FULLSCREEN }

data class BlockSettings(
    val enabled: Boolean = true,
    val homeFeed: Boolean = true,
    val reelsTab: Boolean = true,
    val explore: Boolean = true,
    val reelsElsewhere: Boolean = true,
    val muteWhileHidden: Boolean = true,
)

data class BlockDecision(val target: BlockTarget, val area: Box? = null) {
    companion object {
        val NONE = BlockDecision(BlockTarget.NONE)
    }
}

/**
 * Decides which part of Instagram's screen to cover.
 *
 * Instagram's view IDs are not public and change between app versions. If something stops being
 * hidden after an Instagram update, look at the `HideSideDump` logcat output from a debug build
 * and update the ID sets below.
 */
object ScreenDetector {
    const val INSTAGRAM = "com.instagram.android"

    val TAB_BAR_IDS = setOf("tab_bar")
    val TAB_IDS: Map<Tab, Set<String>> = mapOf(
        Tab.HOME to setOf("feed_tab"),
        Tab.SEARCH to setOf("search_tab"),
        Tab.REELS to setOf("clips_tab"),
        Tab.DIRECT to setOf("direct_tab"),
        Tab.PROFILE to setOf("profile_tab"),
    )

    /** Fallback when IDs don't match: the tabs' (English) content descriptions. */
    val TAB_DESCRIPTIONS: Map<Tab, Set<String>> = mapOf(
        Tab.HOME to setOf("home"),
        Tab.SEARCH to setOf("search and explore", "search", "explore"),
        Tab.REELS to setOf("reels"),
        Tab.DIRECT to setOf("messages", "message", "direct"),
        Tab.PROFILE to setOf("profile"),
    )

    // Verified on Instagram 457 (Dec 2026).
    val STORIES_TRAY_IDS = setOf("reels_tray_container")
    val FEED_ACTION_BAR_IDS = setOf("main_feed_action_bar")
    /** Screens reachable by swiping from Home while the Home tab still reports "selected". */
    val NOT_FEED_IDS = setOf("direct_inbox_action_bar")
    val REEL_VIEWER_IDS = setOf("clips_viewer_view_pager", "clips_viewer_container")
    val SEARCH_BOX_IDS = setOf("action_bar_search_edit_text", "search_edit_text")
    val EXPLORE_GRID_ITEM_IDS = setOf("grid_card_layout_container")
    val BACK_BUTTON_IDS = setOf("action_bar_button_back")

    fun detect(root: NodeSnapshot, settings: BlockSettings): BlockDecision {
        if (!settings.enabled) return BlockDecision.NONE

        val screen = root.bounds
        val nodes = root.visibleNodes().toList()
        val tabBar = nodes.firstOrNull { it.idIn(TAB_BAR_IDS) }
        val tabs = findTabs(tabBar?.visibleNodes()?.toList() ?: nodes, screen)
        val tabBarTop = tabBar?.bounds?.top ?: tabs.values.minOfOrNull { it.bounds.top }
        val reelViewerOpen = nodes.any { it.idIn(REEL_VIEWER_IDS) }

        // No bottom tab bar: a full-screen viewer (reel from DMs/links, stories, camera, ...).
        if (tabBarTop == null) {
            return if (reelViewerOpen && settings.reelsElsewhere) {
                BlockDecision(BlockTarget.REELS_FULLSCREEN, screen)
            } else {
                BlockDecision.NONE
            }
        }

        fun areaFrom(top: Int) = Box(screen.left, top, screen.right, tabBarTop)

        val selected = tabs.entries.firstOrNull { it.value.selectedInSubtree() }?.key
        val tabDecision = when (selected) {
            Tab.REELS ->
                if (settings.reelsTab) block(BlockTarget.REELS_TAB, areaFrom(screen.top)) else null
            Tab.HOME ->
                if (settings.homeFeed) feedTop(nodes)?.let { block(BlockTarget.HOME_FEED, areaFrom(it)) } else null
            Tab.SEARCH ->
                if (settings.explore) {
                    exploreTop(nodes)?.let { block(BlockTarget.EXPLORE, areaFrom(maxOf(it, screen.top))) }
                } else null
            else -> null
        }
        if (tabDecision != null) return tabDecision

        // A reel opened outside the Reels tab (from a DM thread, a profile, a post...).
        if (reelViewerOpen && selected != Tab.REELS && settings.reelsElsewhere) {
            return block(BlockTarget.REELS_FULLSCREEN, areaFrom(screen.top)) ?: BlockDecision.NONE
        }
        return BlockDecision.NONE
    }

    private fun block(target: BlockTarget, area: Box): BlockDecision? =
        if (area.isEmpty) null else BlockDecision(target, area)

    private fun findTabs(candidates: List<NodeSnapshot>, screen: Box): Map<Tab, NodeSnapshot> {
        val byId = TAB_IDS.mapNotNull { (tab, ids) ->
            candidates.firstOrNull { it.idIn(ids) }?.let { tab to it }
        }.toMap()
        if (byId.size >= 2) return byId

        // Only look at the bottom fifth of the screen so a "Reels" label elsewhere doesn't match.
        val bottomBand = screen.bottom - screen.height / 5
        val byDesc = TAB_DESCRIPTIONS.mapNotNull { (tab, descs) ->
            candidates.firstOrNull { n ->
                n.bounds.top >= bottomBand &&
                    n.contentDesc?.trim()?.lowercase()?.let { it in descs } == true
            }?.let { tab to it }
        }.toMap()
        return if (byDesc.size >= 2) byDesc else emptyMap()
    }

    /**
     * Home feed: keep the Stories row (or the header) visible, cover everything below it.
     * Returns null when the feed's header isn't on screen, e.g. the DM inbox swiped in from Home,
     * where Instagram still reports the Home tab as selected.
     */
    private fun feedTop(nodes: List<NodeSnapshot>): Int? {
        if (nodes.any { it.idIn(NOT_FEED_IDS) }) return null
        nodes.firstOrNull { it.idIn(STORIES_TRAY_IDS) }?.let { return it.bounds.bottom }
        nodes.firstOrNull { it.idIn(FEED_ACTION_BAR_IDS) }?.let { return it.bounds.bottom }
        return null
    }

    /**
     * Explore: cover the suggestion grid below the search box. Returns null (don't block) while the
     * user is typing a search, or on a profile/post opened from search (it has a Back button).
     */
    private fun exploreTop(nodes: List<NodeSnapshot>): Int? {
        val box = nodes.firstOrNull { it.idIn(SEARCH_BOX_IDS) }
            ?: nodes.firstOrNull { it.className == "android.widget.EditText" }
        if (box != null) {
            if (box.focused || box.hasTypedText()) return null
            return box.bounds.bottom
        }
        // Search bar scrolled away, but the suggestion grid is still showing.
        if (nodes.any { it.idIn(BACK_BUTTON_IDS) }) return null
        return nodes.filter { it.idIn(EXPLORE_GRID_ITEM_IDS) }.minOfOrNull { it.bounds.top }
    }
}
