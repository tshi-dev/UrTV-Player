package com.urtv.player

import androidx.compose.ui.graphics.toArgb
import com.urtv.player.data.AccentId
import com.urtv.player.data.Appearance
import com.urtv.player.data.Theme
import com.urtv.player.data.ThemeId
import com.urtv.player.ui.resolveSpec
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The theme family (UrTV docs/design/THEME.md): the player is a soft dark by default, light only when the person switches, with
 * THEME.md's colours, box, corners and focus, and every word keeps 4.5:1 on what it stands on.
 */
class ThemeTest {

    @Test fun defaultIsDark() {
        assertSame(Theme.DARK, Theme.DEFAULT)
        assertTrue(Theme.DEFAULT.dark)
        assertFalse(Theme.LIGHT.dark)
        // A new install (no saved look) resolves to the family's dark, with the ink as the accent.
        val a = Appearance()
        assertEquals(ThemeId.Default, a.theme)
        assertEquals(AccentId.Ink, a.accent)
        val s = resolveSpec(a)
        assertTrue(s.dark)
        assertEquals(Theme.DARK.page, s.bg.toArgb())
        assertEquals(Theme.DARK.box, s.surface.toArgb())
        assertEquals(Theme.DARK.text, s.text.toArgb())
        assertEquals(Theme.DARK.sub, s.sub!!.toArgb())
        assertEquals(Theme.DARK.text, s.accent.toArgb())
        assertEquals(Theme.DARK.warn, s.danger.toArgb())
        assertEquals(Theme.over(Theme.DARK.focus, Theme.DARK.page), s.focusSolid.toArgb())
        assertEquals(Theme.DARK.onFocus, s.onFocusSolid.toArgb())
        // Light is the switched side.
        val l = resolveSpec(Appearance(theme = ThemeId.Light))
        assertFalse(l.dark)
        assertEquals(Theme.LIGHT.page, l.bg.toArgb())
        assertEquals(Theme.LIGHT.text, l.text.toArgb())
    }

    @Test fun sizesMatchTheTokens() {
        assertEquals(560, Theme.BOX_W_DP)
        assertEquals(600, Theme.BOX_H_DP)
        assertEquals(22, Theme.RADIUS_BOX_DP)
        assertEquals(14, Theme.RADIUS_BUTTON_DP)
        assertEquals(44, Theme.BUTTON_DP)
        assertEquals(3, Theme.FOCUS_RING_PX)
        assertEquals(8, Theme.SPACE_S_DP)
        assertEquals(16, Theme.SPACE_M_DP)
        assertEquals(24, Theme.SPACE_L_DP)
        assertEquals(22, Theme.TITLE_SP)
        assertEquals(17, Theme.BODY_SP)
        assertEquals(14, Theme.SECONDARY_SP)
    }

    @Test fun coloursMatchTheTokens() {
        val l = Theme.LIGHT; val d = Theme.DARK
        val pairs = listOf(
            l.page to 0xFFECEDEF, l.box to 0xFFFCFCFD, l.line to 0x1F14161A, l.text to 0xFF14161A, l.sub to 0xFF3A3E46,
            l.accent to 0xFF14161A, l.warn to 0xFF8E2A10, l.button to 0x9EFFFFFF, l.focus to 0xF214161A, l.onFocus to 0xFFFFFFFF,
            d.page to 0xFF1E2126, d.box to 0xFF25292F, d.line to 0x29FFFFFF, d.text to 0xFFEEF0F2, d.sub to 0xFFC4C9D0,
            d.accent to 0xFFEEF0F2, d.warn to 0xFFFFC2B3, d.button to 0x8C2A2E35, d.focus to 0xF2EEF0F2, d.onFocus to 0xFF1E2126,
        )
        for ((got, want) in pairs) assertEquals(Integer.toHexString(want.toInt()), Integer.toHexString(got))
    }

    @Test fun everyWordKeeps45To1() {
        for (t in listOf(Theme.LIGHT, Theme.DARK)) {
            for (g in listOf(t.page, Theme.over(t.button, t.page), t.box)) for (ink in listOf(t.text, t.sub, t.warn, t.accent)) {
                val c = Theme.contrast(ink, g)
                assertTrue(c >= 4.5, "${Integer.toHexString(ink)} on ${Integer.toHexString(g)} is $c")
            }
            val f = Theme.over(t.focus, t.page)
            for (ink in listOf(t.onFocus, t.onFocusSub)) {
                val c = Theme.contrast(ink, f)
                assertTrue(c >= 4.5, "${Integer.toHexString(ink)} on the focus is $c")
            }
            // The focus fill itself stands out from the page and the button (a visible focus).
            assertTrue(Theme.contrast(f, t.page) >= 3.0)
            assertTrue(Theme.contrast(f, Theme.over(t.button, t.page)) >= 3.0)
        }
        // The soft dark is not the glare of white on black: text on the box stays well under 18:1 (THEME.md: about 13:1).
        val glare = Theme.contrast(Theme.DARK.text, Theme.DARK.box)
        assertTrue(glare in 11.0..15.0, "text on box is $glare")
    }

    @Test fun theScreensDrawTheTheme() {
        val main = listOf("src/main", "app/src/main").map(::File).first { it.isDirectory }
        val ui = File(main, "kotlin/com/urtv/player")
        fun read(p: String) = File(ui, p).readText()
        val widgets = read("ui/Widgets.kt")
        assertTrue("shape: Shape = Rd(com.urtv.player.data.Theme.RADIUS_BUTTON_DP)" in widgets, "buttons and rows take THEME's corners")
        assertTrue("Theme.FOCUS_RING_PX.dp" in widgets, "the focus ring is THEME's 3 px")
        for (p in listOf("ui/Home.kt", "ui/Settings.kt", "server/LibraryUi.kt"))
            assertTrue("Theme.BOX_W_DP.dp" in read(p) && "Theme.RADIUS_BOX_DP" in read(p), "$p: the one box")
        val store = read("data/Store.kt")
        assertTrue("ThemeId.Default)" in store && "AccentId.Ink)" in store, "a fresh install is the family dark")
        assertTrue("#1E2126" in File(main, "res/values/themes.xml").readText(), "the window is the family dark before the first frame")
        val manifest = File(main, "AndroidManifest.xml").readText()
        assertTrue("android:supportsRtl=\"true\"" in manifest, "RTL kept")
    }
}
