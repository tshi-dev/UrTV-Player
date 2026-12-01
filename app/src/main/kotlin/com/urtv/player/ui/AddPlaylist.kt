package com.urtv.player.ui

import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.urtv.player.R
import com.urtv.player.UrtvApp
import kotlinx.coroutines.launch
import com.urtv.player.data.PlaylistDef
import com.urtv.player.phone.PhoneInput
import com.urtv.player.phone.PhoneServer

private enum class AddMode { Phone, M3u, Xtream }

@Composable
fun AddPlaylistScreen(app: UrtvApp, demo: Triple<String, String, String>? = null, lifetimeMs: Long = 10 * 60_000L, address: () -> java.net.InetAddress? = PhoneServer::lanAddress, onDone: (added: Boolean) -> Unit) {
    BackHandler { onDone(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // While a phone session is renewed the Retry button disappears and Android moves the focus to the nearest tab (the Xtream one in right-to-left):
    // a tab that merely RECEIVES focus then must not switch the page.
    var renewing by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(AddMode.Phone) }
    val tabSpots = remember { AddMode.entries.associateWith { Spot() } }
    val first = tabSpots.getValue(AddMode.Phone)
    LaunchedEffect(Unit) { first.requestSoon() }
    FocusFallback(remember { { tabSpots.getValue(mode).request() } })

    fun save(p: PhoneInput) {
        val xt = p.server.isNotEmpty() && p.user.isNotEmpty()
        val host = (if (xt) p.server else p.url).substringAfter("://").substringBefore('/').substringBefore(':').ifBlank { "Playlist" }
        val def = PlaylistDef(app.store.newId(), p.name.ifBlank { host }, if (xt) PlaylistDef.KIND_XTREAM else PlaylistDef.KIND_M3U, p.url, p.server, p.user, p.pass, p.epg)
        app.store.addPlaylist(def); app.catalog.open(def.id); onDone(true)
    }

    Column(Modifier.fillMaxSize().background(C.bgBrush).padding(horizontal = 128.dp, vertical = 72.dp)) {
        Text(stringResource(R.string.add_playlist), style = T.display)
        Spacer(Modifier.height(40.dp))
        // the three kinds: entered on the selected one; Up and the two ends go nowhere; Down goes into its page
        Row(Modifier.focusZone(entry = { tabSpots.getValue(mode).orDefault() }, up = { FocusStay }, start = { FocusStay }, end = { FocusStay }), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            for (m in AddMode.entries) {
                Tv({ mode = m }, Modifier.height(104.dp), Rd(52), selected = m == mode, onFocus = { if (it && !renewing) mode = m }, spot = tabSpots[m]) {
                    Text(stringResource(when (m) { AddMode.Phone -> R.string.add_phone; AddMode.M3u -> R.string.kind_m3u; AddMode.Xtream -> R.string.kind_xtream }),
                        style = if (m == mode) T.bodyBold else T.body.copy(color = C.muted), modifier = Modifier.align(Alignment.Center).padding(horizontal = 48.dp))
                }
            }
        }
        Spacer(Modifier.height(48.dp))
        // the page of the selected kind: Up from its top returns to that kind (never to a neighbouring one, which would switch the page)
        Box(Modifier.weight(1f).fillMaxWidth().focusZone(up = { tabSpots.getValue(mode).orDefault() }, down = { FocusStay }, start = { FocusStay }, end = { FocusStay })) {
            when (mode) {
                AddMode.Phone -> if (demo == null && app.integrity == com.urtv.player.data.Integrity.Status.Unofficial) UnofficialNote() else PhonePane(demo, ::save, lifetimeMs, address) {
                    // the session was renewed: put the focus back on the Phone tab (the Retry button is replaced by the new code, and focus must not fall onto another tab and switch the page)
                    scope.launch { renewing = true; kotlinx.coroutines.delay(80); first.request(); kotlinx.coroutines.delay(250); renewing = false }
                }
                AddMode.M3u -> FormPane(false, ::save) { tabSpots.getValue(AddMode.M3u).request() }
                AddMode.Xtream -> FormPane(true, ::save) { tabSpots.getValue(AddMode.Xtream).request() }
            }
        }
    }
}

@Composable
private fun PhonePane(demo: Triple<String, String, String>?, onInput: (PhoneInput) -> Unit, lifetimeMs: Long, address: () -> java.net.InetAddress?, onRenewed: () -> Unit) {
    val main = remember { Handler(Looper.getMainLooper()) }
    var info by remember { mutableStateOf<Triple<String, String, String>?>(null) } // url, code, host:port
    var failed by remember { mutableStateOf(false) }
    var closed by remember { mutableStateOf(false) }
    var round by remember { mutableStateOf(0) }
    val retryFr = remember { FocusRequester() }
    // when the session ends the retry button takes the focus (it used to stay on a tab, so OK did nothing useful); it opens a new address and code
    LaunchedEffect(closed) { if (closed) { kotlinx.coroutines.delay(50); runCatching { retryFr.requestFocus() } } }
    DisposableEffect(round) {
        if (demo != null) { info = demo; return@DisposableEffect onDispose { } }
        closed = false; failed = false
        val ip = address()
        val srv = ip?.let { PhoneServer(it, onInput = { i -> main.post { onInput(i) } }, onClosed = { main.post { closed = true } }, lifetimeMs = lifetimeMs) }
        if (srv == null || !srv.start()) { failed = true; info = null } else info = Triple("http://${ip.hostAddress}:${srv.port}/?c=${srv.code}", srv.code, "${ip.hostAddress}:${srv.port}")
        onDispose { srv?.close() }
    }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(96.dp), verticalAlignment = Alignment.CenterVertically) {
        val i = info
        if (i != null && !closed) Qr(i.first, Modifier.size(600.dp))
        else Box(Modifier.size(600.dp), contentAlignment = Alignment.Center) { if (!failed) Spinner() }
        Column(Modifier.weight(1f)) {
            when {
                failed -> { Text(stringResource(R.string.phone_no_lan), style = T.title); Spacer(Modifier.height(16.dp)); Text(stringResource(R.string.phone_no_lan_hint), style = T.body.copy(color = C.muted)) }
                closed -> { Text(stringResource(R.string.phone_closed), style = T.title); Spacer(Modifier.height(40.dp)); TvButton(stringResource(R.string.retry), { onRenewed(); round++ }, primary = true, focusRequester = retryFr) }
                i != null -> {
                    Text(stringResource(R.string.phone_step1), style = T.title)
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.phone_step2), style = T.body.copy(color = C.muted))
                    Spacer(Modifier.height(40.dp))
                    Text(i.third, style = T.title.copy(color = C.accent2), modifier = Modifier.padding(bottom = 8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.phone_code), style = T.body.copy(color = C.muted)); Spacer(Modifier.width(24.dp))
                        Text(i.second.chunked(3).joinToString(" "), style = T.display.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr, letterSpacing = androidx.compose.ui.unit.TextUnit(4f, androidx.compose.ui.unit.TextUnitType.Sp)))
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(stringResource(R.string.phone_safe), style = T.small)
                }
            }
        }
    }
}

@Composable
fun Qr(text: String, modifier: Modifier) {
    val m = remember(text) {
        QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 1, 1, mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
    }
    Canvas(modifier.background(Color.White, Rd(40))) {
        val quiet = size.minDimension * 0.07f
        val cell = (size.minDimension - 2 * quiet) / m.width
        for (y in 0 until m.height) for (x in 0 until m.width) if (m.get(x, y)) drawRect(Color.Black, Offset(quiet + x * cell, quiet + y * cell), Size(cell + 0.6f, cell + 0.6f))
    }
}

@Composable
private fun FormPane(xtream: Boolean, onSave: (PhoneInput) -> Unit, toTabs: () -> Unit) {
    var name by remember { mutableStateOf("") }; var url by remember { mutableStateOf("") }
    var server by remember { mutableStateOf("") }; var user by remember { mutableStateOf("") }; var pass by remember { mutableStateOf("") }
    var epg by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    // one column: Left/Right go nowhere (a narrow button must not slide up to the field above it)
    val noSide = Modifier.focusProperties { left = FocusStay; right = FocusStay }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp, horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
        FocusField(name, { name = it }, stringResource(R.string.f_name), noSide.fillMaxWidth(), onUp = toTabs)
        if (!xtream) FocusField(url, { url = it; err = false }, stringResource(R.string.f_url), noSide.fillMaxWidth(), ltr = true)
        else {
            FocusField(server, { server = it; err = false }, stringResource(R.string.f_server), noSide.fillMaxWidth(), ltr = true)
            FocusField(user, { user = it; err = false }, stringResource(R.string.f_user), noSide.fillMaxWidth(), ltr = true)
            FocusField(pass, { pass = it; err = false }, stringResource(R.string.f_pass), noSide.fillMaxWidth(), password = true, ltr = true)
        }
        FocusField(epg, { epg = it }, stringResource(R.string.f_epg), noSide.fillMaxWidth(), ltr = true, imeAction = androidx.compose.ui.text.input.ImeAction.Done)
        if (err) Text(stringResource(R.string.f_invalid), style = T.body.copy(color = C.danger))
        TvButton(stringResource(R.string.save), {
            val ok = if (xtream) server.isNotBlank() && user.isNotBlank() else url.trim().let { it.startsWith("http://", true) || it.startsWith("https://", true) }
            if (!ok) err = true else onSave(PhoneInput(name.trim(), if (xtream) "" else url.trim(), if (xtream) server.trim() else "", user.trim(), pass, epg.trim()))
        }, noSide, primary = true)
    }
}

/** Shown instead of the LAN pairing page in an unofficial (repackaged) build. */
@Composable
fun UnofficialNote() {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Text(stringResource(R.string.unofficial_build), style = T.title.copy(color = C.danger))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.unofficial_blocked), style = T.body.copy(color = C.muted), modifier = Modifier.width(900.dp))
    }
}
