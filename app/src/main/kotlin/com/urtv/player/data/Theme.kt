package com.urtv.player.data

/**
 * UrTV's theme family (UrTV docs/design/THEME.md): one token set for every UrTV app. A soft dark by default, light only when the person
 * switches («المظهر ← النمط ← فاتح»); the same colours, corners, box and focus as the home, the doctor and the rest. Plain Kotlin on ARGB
 * ints (no Compose), so the JVM tests hold it to THEME.md; [com.urtv.player.ui.resolveSpec] turns it into the screens' ThemeSpec.
 *
 * Sizes: the player draws on a fixed 1920-unit canvas (1 unit = 1 px at 1080p) and its boxes were drawn to THEME.md's numbers in
 * those units (the 540-620 wide dialogs, their 22 corners, the 14-cornered buttons), so one THEME dp is one player unit here: the
 * box, corners and ring keep the same proportion to the screen as in the other apps' boxes. The type scale stays the player's own.
 */
class Theme private constructor(
    val dark: Boolean,
    /** THEME.md §2 */
    val page: Int, val box: Int, val line: Int, val text: Int, val sub: Int, val warn: Int,
    val button: Int, val focus: Int, val onFocus: Int, val onFocusSub: Int,
) {
    /** the glass look's accent is the ink itself */
    val accent get() = text

    companion object {
        /** THEME.md §3: the one box, its corners, button / row corners and height, spacing, the focus ring */
        const val BOX_W_DP = 560; const val BOX_H_DP = 600; const val RADIUS_BOX_DP = 22; const val RADIUS_BUTTON_DP = 14; const val BUTTON_DP = 44
        const val SPACE_S_DP = 8; const val SPACE_M_DP = 16; const val SPACE_L_DP = 24; const val FOCUS_RING_PX = 3
        /** THEME.md §5 */
        const val TITLE_SP = 22; const val BODY_SP = 17; const val SECONDARY_SP = 14

        val LIGHT = Theme(false,
            page = 0xFFECEDEF.toInt(), box = 0xFFFCFCFD.toInt(), line = 0x1F14161A, text = 0xFF14161A.toInt(), sub = 0xFF3A3E46.toInt(),
            warn = 0xFF8E2A10.toInt(), button = 0x9EFFFFFF.toInt(), focus = 0xF214161A.toInt(), onFocus = 0xFFFFFFFF.toInt(), onFocusSub = 0xFFDADCE0.toInt())

        val DARK = Theme(true,
            page = 0xFF1E2126.toInt(), box = 0xFF25292F.toInt(), line = 0x29FFFFFF, text = 0xFFEEF0F2.toInt(), sub = 0xFFC4C9D0.toInt(),
            warn = 0xFFFFC2B3.toInt(), button = 0x8C2A2E35.toInt(), focus = 0xF2EEF0F2.toInt(), onFocus = 0xFF1E2126.toInt(), onFocusSub = 0xFF3A3E46.toInt())

        /** the soft dark (slate, soft white), always, unless the person switches to light */
        val DEFAULT = DARK

        /** a colour drawn over another (alpha blended), opaque */
        fun over(fg: Int, bg: Int): Int {
            val a = (fg ushr 24) / 255f
            fun ch(s: Int) = Math.round(((fg shr s) and 255) * a + ((bg shr s) and 255) * (1 - a))
            return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }

        /** WCAG contrast of two opaque colours */
        fun contrast(x: Int, y: Int): Double {
            val lx = lum(x); val ly = lum(y)
            return (maxOf(lx, ly) + 0.05) / (minOf(lx, ly) + 0.05)
        }

        private fun lum(c: Int) = 0.2126 * ch((c shr 16) and 255) + 0.7152 * ch((c shr 8) and 255) + 0.0722 * ch(c and 255)
        private fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }
    }
}
