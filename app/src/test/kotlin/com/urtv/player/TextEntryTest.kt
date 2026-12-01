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
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyPress
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.urtv.player.ui.FocusField
import com.urtv.player.ui.UrtvTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * The add-list link field must keep every character, however fast they come. `adb shell input text` sends one key-down/key-up pair per
 * character with no frame in between; a keyboard (IME) commits text through the input connection instead. Both paths are driven here
 * without letting a frame (recomposition) run between characters.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = UrtvApp::class, qualifiers = "ar-ldrtl-w960dp-h540dp-xhdpi")
class TextEntryTest {
    @get:Rule val rule = createEmptyComposeRule()
    private var scenario: ActivityScenario<ComponentActivity>? = null
    private val app get() = ApplicationProvider.getApplicationContext<UrtvApp>()
    @Volatile private var value = ""

    @Before fun setUp() { shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, ComponentActivity::class.java.name)) }
    @After fun tearDown() { scenario?.close() }

    private fun settle(ms: Long = 200) { rule.mainClock.autoAdvance = false; shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(ms); Thread.sleep(30) }

    private fun field(raw: Boolean = false) {
        scenario = ActivityScenario.launch(ComponentActivity::class.java).also { sc -> sc.onActivity { a -> a.setContent {
            CompositionLocalProvider(com.urtv.player.ui.LocalAutoLeaveEdit provides false) { UrtvTheme(com.urtv.player.data.Appearance(), 100) {
                var v by remember { mutableStateOf("") }
                if (raw) {
                    val fr = remember { androidx.compose.ui.focus.FocusRequester() }
                    androidx.compose.foundation.text.BasicTextField(v, { v = it; value = it }, androidx.compose.ui.Modifier.focusRequester(fr), singleLine = true)
                    androidx.compose.runtime.LaunchedEffect(Unit) { fr.requestFocus() }
                } else FocusField(v, { v = it; value = it }, "link", ltr = true)
            } }
        } } }
        settle(); settle()
        if (!raw) { rule.onNodeWithText("link").performClick(); repeat(4) { settle() } }     // OK opens the editor
        else repeat(3) { settle() }
    }

    private fun code(c: Char): Int = when (c) {
        in 'a'..'z' -> AKey.KEYCODE_A + (c - 'a'); in '0'..'9' -> AKey.KEYCODE_0 + (c - '0')
        '.' -> AKey.KEYCODE_PERIOD; '/' -> AKey.KEYCODE_SLASH; '-' -> AKey.KEYCODE_MINUS; else -> error("no key for $c")
    }
    private fun ev(action: Int, c: Int) = KeyEvent(AKey(0, 0, action, c, 0, 0, android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0))
    /** What `adb shell input text` does: a key-down and key-up per character, back to back, no frame in between. */
    private fun typeFast(text: String) { for (c in text) { rule.onNode(isFocused()).performKeyPress(ev(AKey.ACTION_DOWN, code(c))); rule.onNode(isFocused()).performKeyPress(ev(AKey.ACTION_UP, code(c))) } }

    @Test fun keysSentFasterThanFramesAreAllKept() {
        field()
        typeFast("https"); settle(); settle()
        assertEquals("https", value, "https")
        typeFast("iptv.example/list.m3u"); settle(); settle()
        assertEquals("httpsiptv.example/list.m3u", value)
    }

    @Test fun keysSentOneFrameApartAreAllKept() {
        field()
        for (c in "https") { typeFast(c.toString()); settle() }
        assertEquals("https", value)
    }

    @Test fun textCommittedByAKeyboardFasterThanFramesIsAllKept() {
        field()
        var ic: android.view.inputmethod.InputConnection? = null
        scenario!!.onActivity { a ->
            fun find(v: android.view.View): android.view.View? = if (v.javaClass.simpleName == "AndroidComposeView") v else (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
            ic = find(a.window.decorView)?.onCreateInputConnection(android.view.inputmethod.EditorInfo())
        }
        org.junit.Assume.assumeTrue("no input connection in this test environment", ic != null)
        scenario!!.onActivity { for (c in "https://iptv.example/list.m3u") ic!!.commitText(c.toString(), 1) }
        settle(); settle()
        assertEquals("https://iptv.example/list.m3u", value)
    }

    @Test fun composeBasicTextFieldAloneWithKeysFasterThanFrames() {
        field(raw = true)
        typeFast("https"); settle(); settle()
        assertEquals("https", value, "the plain Compose text field, without any of our code")
    }
}
