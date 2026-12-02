package com.hideside.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenDetectorTest {

    private val screen = Box(0, 0, 1080, 2400)
    private val tabBarTop = 2250
    private val all = BlockSettings()

    private fun node(
        id: String? = null,
        cls: String = "android.view.View",
        desc: String? = null,
        text: String? = null,
        selected: Boolean = false,
        focused: Boolean = false,
        hint: Boolean = false,
        visible: Boolean = true,
        b: Box = screen,
        children: List<NodeSnapshot> = emptyList(),
    ) = NodeSnapshot(
        viewId = id?.let { "com.instagram.android:id/$it" },
        className = cls,
        contentDesc = desc,
        text = text,
        selected = selected,
        focused = focused,
        showingHint = hint,
        visible = visible,
        bounds = b,
        children = children,
    )

    private fun tabBar(selected: Tab?): NodeSnapshot {
        val ids = listOf(
            Tab.HOME to "feed_tab", Tab.SEARCH to "search_tab", Tab.REELS to "clips_tab",
            Tab.DIRECT to "direct_tab", Tab.PROFILE to "profile_tab",
        )
        val tabs = ids.mapIndexed { i, (tab, id) ->
            node(id = id, selected = tab == selected, b = Box(i * 216, tabBarTop, (i + 1) * 216, 2400))
        }
        return node(id = "tab_bar", b = Box(0, tabBarTop, 1080, 2400), children = tabs)
    }

    private fun screenOf(vararg kids: NodeSnapshot) = node(b = screen, children = kids.toList())

    private val actionBar = node(id = "main_feed_action_bar", b = Box(0, 80, 1080, 220))
    private val storiesTray = node(id = "reels_tray_container", b = Box(0, 220, 1080, 480))
    private val feedList = node(id = "list", cls = "androidx.recyclerview.widget.RecyclerView", b = Box(0, 220, 1080, tabBarTop))

    private fun searchBox(focused: Boolean = false, text: String? = "Search", hint: Boolean = true) =
        node(id = "action_bar_search_edit_text", cls = "android.widget.EditText",
            text = text, hint = hint, focused = focused, b = Box(40, 100, 1040, 200))

    @Test fun `home feed is covered below the stories row`() {
        val d = ScreenDetector.detect(screenOf(actionBar, feedList, storiesTray, tabBar(Tab.HOME)), all)
        assertEquals(BlockDecision(BlockTarget.HOME_FEED, Box(0, 480, 1080, tabBarTop)), d)
    }

    @Test fun `home feed without stories row is covered below the action bar`() {
        val d = ScreenDetector.detect(screenOf(actionBar, feedList, tabBar(Tab.HOME)), all)
        assertEquals(BlockDecision(BlockTarget.HOME_FEED, Box(0, 220, 1080, tabBarTop)), d)
    }

    @Test fun `DM inbox swiped in from Home is not blocked`() {
        // Instagram 457 keeps feed_tab selected while the inbox slides in from the right.
        val inbox = node(id = "direct_inbox_action_bar", b = Box(0, 95, 1080, 253))
        val d = ScreenDetector.detect(screenOf(inbox, tabBar(Tab.HOME)), all)
        assertEquals(BlockDecision.NONE, d)
    }

    @Test fun `home tab without any feed header is not blocked`() {
        val d = ScreenDetector.detect(screenOf(feedList, tabBar(Tab.HOME)), all)
        assertEquals(BlockDecision.NONE, d)
    }

    @Test fun `home feed toggle off leaves the feed alone`() {
        val d = ScreenDetector.detect(screenOf(actionBar, storiesTray, tabBar(Tab.HOME)), all.copy(homeFeed = false))
        assertEquals(BlockDecision.NONE, d)
    }

    @Test fun `reels tab is covered down to the tab bar`() {
        val viewer = node(id = "clips_viewer_view_pager", b = Box(0, 0, 1080, tabBarTop))
        val d = ScreenDetector.detect(screenOf(viewer, tabBar(Tab.REELS)), all)
        assertEquals(BlockDecision(BlockTarget.REELS_TAB, Box(0, 0, 1080, tabBarTop)), d)
    }

    @Test fun `reels tab toggle off is respected even though the viewer is open`() {
        val viewer = node(id = "clips_viewer_view_pager", b = Box(0, 0, 1080, tabBarTop))
        val d = ScreenDetector.detect(screenOf(viewer, tabBar(Tab.REELS)), all.copy(reelsTab = false))
        assertEquals(BlockDecision.NONE, d)
    }

    @Test fun `explore grid is covered below the search box`() {
        val d = ScreenDetector.detect(screenOf(searchBox(), tabBar(Tab.SEARCH)), all)
        assertEquals(BlockDecision(BlockTarget.EXPLORE, Box(0, 200, 1080, tabBarTop)), d)
    }

    @Test fun `typing a search is not blocked`() {
        val focused = ScreenDetector.detect(screenOf(searchBox(focused = true), tabBar(Tab.SEARCH)), all)
        assertEquals(BlockDecision.NONE, focused)
        val typed = ScreenDetector.detect(screenOf(searchBox(text = "natgeo", hint = false), tabBar(Tab.SEARCH)), all)
        assertEquals(BlockDecision.NONE, typed)
    }

    @Test fun `profile opened from search is not blocked`() {
        val profileHeader = node(id = "profile_header_container", b = Box(0, 80, 1080, 900))
        val d = ScreenDetector.detect(screenOf(profileHeader, tabBar(Tab.SEARCH)), all)
        assertEquals(BlockDecision.NONE, d)
    }

    private fun gridItem(top: Int) = node(id = "grid_card_layout_container", b = Box(0, top, 356, top + 476))

    @Test fun `explore grid with the search bar scrolled away is still covered`() {
        val d = ScreenDetector.detect(screenOf(gridItem(95), gridItem(577), tabBar(Tab.SEARCH)), all)
        assertEquals(BlockDecision(BlockTarget.EXPLORE, Box(0, 95, 1080, tabBarTop)), d)
    }

    @Test fun `profile grid opened from search (has Back button) is not blocked`() {
        val back = node(id = "action_bar_button_back", b = Box(0, 95, 158, 252))
        val d = ScreenDetector.detect(screenOf(back, gridItem(900), tabBar(Tab.SEARCH)), all)
        assertEquals(BlockDecision.NONE, d)
    }

    @Test fun `full-screen reel opened from a DM is covered entirely`() {
        val viewer = node(id = "clips_viewer_view_pager", b = screen)
        val d = ScreenDetector.detect(screenOf(viewer), all)
        assertEquals(BlockDecision(BlockTarget.REELS_FULLSCREEN, screen), d)
    }

    @Test fun `reel inside the messages tab is covered above the tab bar`() {
        val viewer = node(id = "clips_viewer_view_pager", b = Box(0, 0, 1080, tabBarTop))
        val d = ScreenDetector.detect(screenOf(viewer, tabBar(Tab.DIRECT)), all)
        assertEquals(BlockDecision(BlockTarget.REELS_FULLSCREEN, Box(0, 0, 1080, tabBarTop)), d)
    }

    @Test fun `reels elsewhere toggle off leaves DM reels alone`() {
        val viewer = node(id = "clips_viewer_view_pager", b = screen)
        val d = ScreenDetector.detect(screenOf(viewer), all.copy(reelsElsewhere = false))
        assertEquals(BlockDecision.NONE, d)
    }

    @Test fun `messages, profile and stories viewer are never blocked`() {
        val inbox = node(id = "inbox_list", b = Box(0, 200, 1080, tabBarTop))
        assertEquals(BlockDecision.NONE, ScreenDetector.detect(screenOf(inbox, tabBar(Tab.DIRECT)), all))
        assertEquals(BlockDecision.NONE, ScreenDetector.detect(screenOf(tabBar(Tab.PROFILE)), all))
        val story = node(id = "reel_viewer_root", b = screen)
        assertEquals(BlockDecision.NONE, ScreenDetector.detect(screenOf(story), all))
    }

    @Test fun `master switch off disables everything`() {
        val d = ScreenDetector.detect(screenOf(storiesTray, tabBar(Tab.HOME)), all.copy(enabled = false))
        assertEquals(BlockDecision.NONE, d)
    }

    @Test fun `hidden tab bar is ignored`() {
        val hiddenBar = tabBar(Tab.HOME).copy(visible = false)
        val d = ScreenDetector.detect(screenOf(storiesTray, hiddenBar), all)
        assertEquals(BlockDecision.NONE, d)
    }

    @Test fun `tabs are recognised by content description when IDs change`() {
        val names = listOf("Home", "Search and explore", "Reels", "Messages", "Profile")
        val tabs = names.mapIndexed { i, name ->
            node(desc = name, selected = name == "Reels", b = Box(i * 216, tabBarTop, (i + 1) * 216, 2400))
        }
        val bar = node(b = Box(0, tabBarTop, 1080, 2400), children = tabs)
        val d = ScreenDetector.detect(screenOf(bar), all)
        assertEquals(BlockDecision(BlockTarget.REELS_TAB, Box(0, 0, 1080, tabBarTop)), d)
    }

    @Test fun `a Reels label high on the screen is not mistaken for the tab bar`() {
        val label = node(desc = "Reels", selected = true, b = Box(300, 300, 500, 360))
        val other = node(desc = "Home", b = Box(0, 300, 200, 360))
        val d = ScreenDetector.detect(screenOf(label, other), all)
        assertEquals(BlockDecision.NONE, d)
    }
}
