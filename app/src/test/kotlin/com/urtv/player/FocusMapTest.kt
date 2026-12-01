package com.urtv.player

import android.content.ComponentName
import android.view.KeyEvent as AKey
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.urtv.player.data.PlaylistDef
import com.urtv.player.ui.Tab
import com.urtv.player.ui.UrtvTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The D-pad map of every screen, walked with real key events in Arabic (right-to-left) on a TV-sized screen: each press says where the
 * focus must land. RIGHT-TO-LEFT: the start side is the RIGHT, so "toward the rail" is Right and "along a row" is Left.
 * Nothing in these walks may start playback (only OK plays).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = UrtvApp::class, qualifiers = "ar-ldrtl-w960dp-h540dp-xhdpi")
class FocusMapTest {
    @get:Rule val rule = createEmptyComposeRule()
    private var scenario: ActivityScenario<ComponentActivity>? = null
    private val app get() = ApplicationProvider.getApplicationContext<UrtvApp>()
    private var plays = 0

    @Before fun setUp() { shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, ComponentActivity::class.java.name)) }
    @After fun tearDown() { scenario?.close() }

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        scenario = ActivityScenario.launch(ComponentActivity::class.java).also { sc -> sc.onActivity { a -> a.setContent {
            CompositionLocalProvider(com.urtv.player.ui.LocalAutoLeaveEdit provides false) { UrtvTheme(com.urtv.player.data.Appearance(), 100) { content() } }
        } } }
    }

    private fun settle(ms: Long = 200) { rule.mainClock.autoAdvance = false; shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(ms); Thread.sleep(30) }
    private fun until(timeoutMs: Long, what: String, cond: () -> Boolean) { var rounds = (timeoutMs / 30).toInt(); while (!cond()) { check(rounds-- > 0) { "$what: not met; focus=${focused()} screen=${texts().take(14)}" }; settle() } }

    private fun texts(): List<String> = rule.onAllNodes(SemanticsMatcher("any text") { it.config.contains(SemanticsProperties.Text) }).fetchSemanticsNodes()
        .flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
    private fun focused(): List<String> = rule.onAllNodes(isFocused()).fetchSemanticsNodes().flatMap { n -> if (n.config.contains(SemanticsProperties.Text)) n.config[SemanticsProperties.Text].map { it.text } else emptyList() }
    private fun s(id: Int) = app.getString(id)

    private fun native(action: Int, code: Int) = AKey(android.os.SystemClock.uptimeMillis(), android.os.SystemClock.uptimeMillis(), action, code, 0, 0, android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0)
    private fun target() = if (rule.onAllNodes(isFocused()).fetchSemanticsNodes().isNotEmpty()) rule.onNode(isFocused()) else rule.onRoot()
    /** One press of a remote key (down then up), the way the TV delivers it, then the screen settles. */
    private fun press(code: Int) { target().performKeyPress(KeyEvent(native(AKey.ACTION_DOWN, code))); target().performKeyPress(KeyEvent(native(AKey.ACTION_UP, code))); settle(); settle() }
    private fun up() = press(AKey.KEYCODE_DPAD_UP)
    private fun down() = press(AKey.KEYCODE_DPAD_DOWN)
    private fun left() = press(AKey.KEYCODE_DPAD_LEFT)
    private fun right() = press(AKey.KEYCODE_DPAD_RIGHT)
    private fun ok() = press(AKey.KEYCODE_DPAD_CENTER)

    private fun assertFocus(expected: String, step: String) = assertTrue(focused().any { it == expected }, "$step: expected the focus on «$expected», got ${focused()}")

    // ---- data
    private fun seed(epg: Boolean = false) {
        app.store.addPlaylist(PlaylistDef("demo", "demo", "m3u", url = "http://example.com/list.m3u"))
        val dir = File(app.filesDir, "cache").apply { mkdirs() }
        val groups = listOf("أخبار", "رياضة", "أطفال")
        File(dir, "ch_demo.tsv").writeText((1..40).joinToString("\n") { i -> listOf("c$i", "قناة تجريبية $i", "http://example.com/s/$i.m3u8", groups[i % 3], "", "ex$i", "").joinToString("\t") } + "\n")
        if (epg) {
            fun t(ms: Long) = java.text.SimpleDateFormat("yyyyMMddHHmmss Z", java.util.Locale.US).format(java.util.Date(ms))
            val h = 3_600_000L; val base = (System.currentTimeMillis() / h) * h - h
            File(dir, "epg_demo.xml").writeText("<tv>" + (1..40).joinToString("") { i ->
                (0 until 6).joinToString("") { k -> "<programme start=\"${t(base + k * h)}\" stop=\"${t(base + (k + 1) * h)}\" channel=\"ex$i\"><title>برنامج $i-${k + 1}</title></programme>" }
            } + "</tv>")
        }
        app.catalog.open("demo")
        val end = System.currentTimeMillis() + 15_000
        while (app.catalog.state.value.channels.isEmpty() || !app.store.ready.value || (epg && app.catalog.epg.value.isEmpty)) { check(System.currentTimeMillis() < end) { "playlist did not load" }; shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(30) }
        app.splashDone = true; app.langGate = false
    }
    private fun name(i: Int) = "قناة تجريبية $i"
    private fun recents(vararg ns: Int) { val ch = app.catalog.state.value.channels; ns.forEach { app.store.pushRecent(com.urtv.player.ui.chKey("demo", ch[it - 1])) } }

    private fun home(start: Tab) = show {
        var tab by remember { mutableStateOf(start) }
        com.urtv.player.ui.HomeScreen(app, tab, { tab = it }, onPlay = { _, _ -> plays++ }, onAdd = {}, onLanguage = {}, restoreKey = null, onRestored = {})
    }
    /** True when the focus is in the tab bar (the Settings section «خادم المنزل» shares its words with the tab-bar button). */
    private fun focusInTabBar(): Boolean {
        val f = rule.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull() ?: return false
        val bar = rule.onAllNodes(hasText(s(R.string.tab_settings)) and hasClickAction()).fetchSemanticsNodes().first()
        return f.boundsInRoot.top <= bar.boundsInRoot.bottom
    }

    // ------------------------------------------------------------------ Home

    @Test fun homeUpFromTheRecentChannelsGoesToTheHomeTabNeverTheServerButton() {
        seed(); recents(3, 4, 5, 6, 7, 8)             // newest first: 8, 7, 6 ...
        home(Tab.Home)
        until(8_000, "the Home tab takes the focus") { focused().any { it == s(R.string.tab_home) } }
        down(); assertFocus(name(8), "Down from the Home tab: the first card of the first row («آخر القنوات»)")
        left(); left(); assertFocus(name(6), "Left in right-to-left walks along the row")
        up(); assertFocus(s(R.string.tab_home), "Up from the row: the Home tab (the selected one), not «خادم المنزل» at the far left")
        down(); assertFocus(name(8), "Down again: the first card, every time")
        right(); assertFocus(name(8), "Right at the row's start: nowhere")
        down(); assertFocus(name(8), "Down below the last row: nowhere (never into another page)")
        for (k in 1..3) { up(); down() }
        assertFocus(name(8), "Up/Down repeated keeps to the tab and the first card")
        assertEquals(0, plays, "moving the focus never starts playback")
        ok(); assertEquals(1, plays, "OK on the card plays it")
    }

    @Test fun homeTabBarEndsGoNowhereAndTheServerButtonIsNotATab() {
        seed(); recents(3)
        home(Tab.Home)
        until(8_000, "the Home tab takes the focus") { focused().any { it == s(R.string.tab_home) } }
        right(); assertFocus(s(R.string.tab_home), "Right of Home (the start of the bar in right-to-left): nowhere")
        up(); assertFocus(s(R.string.tab_home), "Up from the bar: nowhere")
        repeat(6) { left() }
        assertFocus(s(R.string.srv_tab_server), "Left along the bar ends on «خادم المنزل»")
        down(); assertFocus(s(R.string.srv_tab_server), "Down from «خادم المنزل» (a button, it has no page here): nowhere")
        assertTrue(texts().any { it == s(R.string.set_general) }, "the page is still the last tab passed (Settings); focusing the button did not open anything")
        right(); assertFocus(s(R.string.tab_settings), "back to the Settings tab")
        assertEquals(0, plays)
    }

    // ------------------------------------------------------------------ Channels

    @Test fun channelsTabSearchListAndRailMeetOnlyThroughTheirEntries() {
        seed()
        home(Tab.Live)
        until(8_000, "the Live tab takes the focus") { focused().any { it == s(R.string.tab_live) } }
        down(); assertFocus(s(R.string.search_hint), "Down from the tab: the search box")
        down(); assertFocus(name(1), "Down from the search box: the first channel")
        down(); down(); assertFocus(name(3), "Down walks the list")
        right(); assertFocus(s(R.string.all_channels), "Right (toward the rail in right-to-left): the SELECTED group, not the one level with the row")
        down(); assertFocus(s(R.string.tab_favs), "Down walks the rail (and shows that group)")
        up(); assertFocus(s(R.string.all_channels), "Up on the rail")
        left(); assertFocus(name(1), "Left (toward the list): its first channel")
        left(); assertFocus(name(1), "Left past the list: nowhere (the preview pane is not a stop)")
        up(); assertFocus(s(R.string.search_hint), "Up from the first channel: the search box")
        up(); assertFocus(s(R.string.tab_live), "Up from the search box: the Live tab")
        assertEquals(0, plays, "moving the focus never starts playback")
    }

    // ------------------------------------------------------------------ Guide

    @Test fun guideDownLandsOnWhatIsOnNowAndUpReturnsToTheGuideTab() {
        seed(epg = true)
        home(Tab.Guide)
        until(8_000, "the Guide tab takes the focus") { focused().any { it == s(R.string.tab_guide) } }
        until(5_000, "the grid is shown") { texts().any { it.startsWith("برنامج 1-") } }
        down(); assertTrue(focused().any { it == "برنامج 1-2" }, "Down from the Guide tab: what is on NOW on the first channel, got ${focused()}")
        down(); assertTrue(focused().any { it == "برنامج 2-2" }, "Down: the same time on the next channel, got ${focused()}")
        left(); assertTrue(focused().any { it == "برنامج 2-3" }, "Left (later, in right-to-left): the next programme, got ${focused()}")
        up(); assertTrue(focused().any { it.startsWith("برنامج 1-") }, "Up: the first channel, got ${focused()}")
        up(); assertFocus(s(R.string.tab_guide), "Up from the first channel: the Guide tab")
        assertEquals(0, plays, "moving the focus never starts playback")
    }

    // ------------------------------------------------------------------ Settings

    @Test fun settingsRailAndRowsMeetOnlyThroughTheSelectedSectionAndUpAlwaysEndsOnTheSettingsTab() {
        seed(); recents(3, 4)
        home(Tab.Settings)
        until(8_000, "the Settings tab takes the focus") { focused().any { it == s(R.string.tab_settings) } }
        down(); assertFocus(s(R.string.set_general), "Down from the tab: the selected section")
        down(); assertFocus(s(R.string.set_playlists), "Down walks the sections")
        right(); assertFocus(s(R.string.set_playlists), "Right (the start side): nowhere")
        left(); assertTrue(focused().any { it == "demo" }, "Left (toward the rows): the first row of the section, got ${focused()}")
        for (k in 1..4) { down(); assertTrue(!focusInTabBar() && texts().none { it == s(R.string.recent_channels) }, "Down $k stays in the Settings page, got ${focused()}") }
        right(); assertFocus(s(R.string.set_playlists), "Right from any row: the SELECTED section (it does not switch the page)")
        for (k in 1..8) { up(); assertTrue(!focusInTabBar() || focused().any { it == s(R.string.tab_settings) }, "Up $k never lands on another tab, got ${focused()}") }
        assertFocus(s(R.string.tab_settings), "Up from the top: the Settings tab")
        for (k in 1..3) { down(); up() }
        assertFocus(s(R.string.tab_settings), "Down/Up sequences return to the Settings tab")
        assertTrue(texts().none { it == s(R.string.recent_channels) }, "the Home page (recent channels) never appeared")
        assertEquals(0, plays, "no Down/Up sequence starts playback")
    }

    // ------------------------------------------------------------------ Home server

    @Test fun homeServerPillsAndPage() {
        var iptv = 0
        app.splashDone = true; app.langGate = false
        show { com.urtv.player.server.ServerRoot(app, onLanguage = {}, onIptv = { iptv++ }) }
        until(8_000, "with no server yet, «add server» takes the focus") { focused().any { it == s(R.string.srv_add_server) } }
        down(); assertFocus(s(R.string.srv_add_server), "Down past the page: nowhere")
        left(); right(); assertFocus(s(R.string.srv_add_server), "sideways from the page's button: nowhere")
        up(); assertFocus(s(R.string.srv_tab_home), "Up: the selected pill")
        down(); assertFocus(s(R.string.srv_add_server), "Down from the pill: the page's button")
        up()
        left(); assertFocus(s(R.string.tab_settings), "Left (right-to-left): the next pill, and its page shows")
        down(); assertFocus(s(R.string.set_general), "Down from Settings: its selected section")
        up(); assertFocus(s(R.string.srv_settings_title), "Up: the section above («خادم المنزل», first in the rail)")
        up(); assertFocus(s(R.string.tab_settings), "Up from the top section: back to the Settings pill")
        left(); assertFocus(s(R.string.srv_tab_iptv), "Left: «IPTV»")
        assertEquals(0, iptv, "focusing «IPTV» does not leave the home server (only OK does)")
        left(); assertFocus(s(R.string.srv_tab_iptv), "the end of the pills: nowhere")
        down(); assertFocus(s(R.string.srv_tab_iptv), "Down from «IPTV» (a button): nowhere")
        ok(); assertEquals(1, iptv, "OK on «IPTV» opens it")
    }

    // ------------------------------------------------------------------ Add list

    @Test fun addListKindsAndFormKeepToTheSelectedKind() {
        var done = 0
        app.splashDone = true; app.langGate = false
        show { com.urtv.player.ui.AddPlaylistScreen(app, demo = Triple("http://192.0.2.1:8080/?c=123456", "123456", "192.0.2.1:8080")) { done++ } }
        until(8_000, "the phone kind takes the focus") { focused().any { it == s(R.string.add_phone) } }
        left(); assertFocus(s(R.string.kind_m3u), "Left (right-to-left): the M3U kind, its form shows")
        down(); assertFocus(s(R.string.f_name), "Down: the first field")
        down(); assertFocus(s(R.string.f_url), "Down: the link")
        down(); assertFocus(s(R.string.f_epg), "Down: the guide link")
        down(); assertFocus(s(R.string.save), "Down: Save")
        down(); assertFocus(s(R.string.save), "Down past Save: nowhere")
        left(); right(); assertFocus(s(R.string.save), "sideways from Save: nowhere")
        up(); up(); up(); assertFocus(s(R.string.f_name), "Up walks back to the first field")
        up(); assertFocus(s(R.string.kind_m3u), "Up from the first field: the SELECTED kind (not the phone one)")
        up(); assertFocus(s(R.string.kind_m3u), "Up from the kinds: nowhere")
        assertTrue(texts().any { it == s(R.string.f_url) }, "still the M3U form")
        assertEquals(0, done, "nothing was saved or closed")
    }

    // ------------------------------------------------------------------ OK only acts where it was pressed

    @Test fun aKeyUpOfOkWhoseKeyDownHappenedElsewhereDoesNotClick() {
        var clicks = 0
        show { com.urtv.player.ui.Tv({ clicks++ }) { androidx.tv.material3.Text("card") } }
        settle()
        rule.onNode(hasText("card") and hasClickAction()).performSemanticsAction(SemanticsActions.RequestFocus)
        settle()
        assertFocus("card", "focused")
        rule.onNode(isFocused()).performKeyPress(KeyEvent(native(AKey.ACTION_UP, AKey.KEYCODE_DPAD_CENTER)))     // the key-down went to the screen before
        settle()
        assertEquals(0, clicks, "an orphan OK key-up does nothing")
        ok()
        assertEquals(1, clicks, "a full OK press clicks")
    }
}
