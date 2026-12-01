package com.urtv.player.ui

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/*
 * The D-pad focus graph, written down instead of left to Android's geometric search.
 *
 * Every screen is cut into ZONES (a tab bar, a category rail, a list, a dialog). Inside a zone the remote moves to the neighbour as usual;
 * a press that would LEAVE a zone goes exactly where that zone says (or nowhere), and a press that ENTERS a zone lands on the one place the
 * zone names (the selected tab, the selected category, the search box), never on whatever happens to be geometrically closest.
 */

/**
 * A place focus can be sent to: a [FocusRequester] that knows whether it is on screen. Sending focus to a requester that is not attached
 * throws, so every redirect goes through [orDefault]: an absent target falls back to the normal search instead of crashing.
 */
@Stable
class Spot {
    val requester = FocusRequester()
    internal var attached = 0
    /** True while this element (or something inside it) holds the focus. */
    var focused = false
        internal set
    val ready: Boolean get() = attached > 0
    fun orDefault(): FocusRequester = if (ready) requester else FocusRequester.Default
    /**
     * Asks for the focus now; true only when it actually arrived (a request made before the window can take focus, in the first frames of a
     * screen, is refused without an error, so callers that must succeed retry with [requestSoon]).
     */
    fun request(): Boolean { if (!ready) return false; runCatching { requester.requestFocus() }; return focused }
}

private data class SpotElement(val spot: Spot) : ModifierNodeElement<SpotNode>() {
    override fun create() = SpotNode(spot)
    override fun androidx.compose.ui.platform.InspectorInfo.inspectableProperties() { name = "spot"; properties["ready"] = spot.ready }
    override fun update(node: SpotNode) {
        if (node.spot !== spot) { if (node.isAttached) { node.spot.attached--; node.spot.focused = false; spot.attached++ }; node.spot = spot }
    }
}
private class SpotNode(var spot: Spot) : Modifier.Node(), androidx.compose.ui.focus.FocusEventModifierNode {
    override fun onAttach() { spot.attached++ }
    override fun onDetach() { spot.attached--; spot.focused = false }
    override fun onFocusEvent(focusState: androidx.compose.ui.focus.FocusState) { spot.focused = focusState.hasFocus }
}

/** Marks this element (or the first focusable inside it) as [spot]. */
fun Modifier.spot(spot: Spot?): Modifier = if (spot == null) this else this.then(SpotElement(spot)).focusRequester(spot.requester)

/** Requests the focus on [spot] as soon as it is on screen (a screen that was just composed is laid out a frame or two later). */
suspend fun Spot.requestSoon(frames: Int = 60): Boolean {
    repeat(frames) { if (request()) return true; kotlinx.coroutines.delay(16) }
    return false
}

private fun FocusDirection.isMove() = this == FocusDirection.Up || this == FocusDirection.Down || this == FocusDirection.Left || this == FocusDirection.Right

/**
 * A focus zone. [up]/[down]/[start]/[end] say where a press that leaves the zone goes: a requester, [FocusRequester.Default] (carry on to the
 * enclosing zone / the normal search) or [FocusRequester.Cancel] (stay). [entry] is where a D-pad press INTO the zone lands; a programmatic
 * request for one element inside (restoring a row) is left alone. Start/end follow the layout direction, so right-to-left is mirrored for free.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Modifier.focusZone(
    entry: () -> FocusRequester = { FocusRequester.Default },
    up: () -> FocusRequester = { FocusRequester.Default },
    down: () -> FocusRequester = { FocusRequester.Default },
    start: () -> FocusRequester = { FocusRequester.Default },
    end: () -> FocusRequester = { FocusRequester.Default },
): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return this.focusProperties {
        enter = { d -> if (d.isMove()) entry() else FocusRequester.Default }
        exit = { d ->
            when (d) {
                FocusDirection.Up -> up()
                FocusDirection.Down -> down()
                FocusDirection.Left -> if (rtl) end() else start()
                FocusDirection.Right -> if (rtl) start() else end()
                else -> FocusRequester.Default
            }
        }
    }.focusGroup()
}

/** "Stay where you are": a move that goes nowhere. */
@OptIn(ExperimentalComposeUiApi::class)
val FocusStay: FocusRequester = FocusRequester.Cancel

/** A dialog or overlay: focus cannot leave it with the D-pad. */
@Composable
fun Modifier.focusTrap(): Modifier = focusZone(up = { FocusStay }, down = { FocusStay }, start = { FocusStay }, end = { FocusStay })

/**
 * Content that is leaving the screen (still drawn for its fade): nothing inside can take the focus and keys are not acted on, so a press made
 * during a screen change can never land on (or click) the old screen.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.inert(inert: Boolean): Modifier = this
    .focusProperties { if (inert) enter = { FocusRequester.Cancel } }
    .focusGroup()
    .onPreviewKeyEvent { inert && it.key != Key.Back }

internal fun androidx.compose.ui.input.key.KeyEvent.isOk() = key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter

/**
 * OK acts only when it was pressed HERE. Compose clicks on the key-up of OK; when the key-down was handled somewhere else (a player opening its
 * channel list on OK-down, a screen that changed on OK-down, an IME action) the matching key-up arrives at whatever has the focus next, and that
 * element must not fire. A key-up whose key-down this element did not see is swallowed.
 */
fun Modifier.okGuard(): Modifier = this.then(OkGuardElement)

private object OkGuardElement : ModifierNodeElement<OkGuardNode>() {
    override fun create() = OkGuardNode()
    override fun androidx.compose.ui.platform.InspectorInfo.inspectableProperties() { name = "okGuard" }
    override fun update(node: OkGuardNode) {}
    override fun hashCode() = 0x0c0de
    override fun equals(other: Any?) = other === this
}

private class OkGuardNode : Modifier.Node(), androidx.compose.ui.input.key.KeyInputModifierNode, androidx.compose.ui.focus.FocusEventModifierNode {
    private var downSeen = false
    override fun onFocusEvent(focusState: androidx.compose.ui.focus.FocusState) { if (!focusState.hasFocus) downSeen = false }
    override fun onPreKeyEvent(event: androidx.compose.ui.input.key.KeyEvent): Boolean {
        if (!event.isOk()) return false
        return when (event.type) {
            KeyEventType.KeyDown -> { if (event.nativeKeyEvent.repeatCount == 0) downSeen = true; false }
            KeyEventType.KeyUp -> { val orphan = !downSeen; downSeen = false; orphan }
            else -> false
        }
    }
    override fun onKeyEvent(event: androidx.compose.ui.input.key.KeyEvent) = false
}


/** What a screen does when nothing holds the focus (see AppContent's safety net); null = move to the first focusable. */
val LocalFocusFallback = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.MutableState<(() -> Boolean)?>?> { null }

/** Registers [fallback] (return true when it placed the focus) while this screen is shown. Pass a remembered lambda. */
@Composable
fun FocusFallback(fallback: () -> Boolean) {
    val holder = LocalFocusFallback.current
    androidx.compose.runtime.DisposableEffect(holder, fallback) { holder?.value = fallback; onDispose { if (holder?.value === fallback) holder.value = null } }
}
