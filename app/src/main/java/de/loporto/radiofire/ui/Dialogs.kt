package de.loporto.radiofire.ui

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import de.loporto.radiofire.data.FavoriteList
import kotlinx.coroutines.delay

@Composable
fun DialogHost(vm: MainViewModel, d: DialogState, lists: List<FavoriteList>) {
    val close = { vm.dialog = null }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.width(440.dp).clip(RoundedCornerShape(26.dp)).background(RF.Panel)
                .border(1.dp, RF.Text.copy(alpha = 0.08f), RoundedCornerShape(26.dp))
                .padding(26.dp)
        ) {
            when (d) {
                is DialogState.AddToList -> {
                    Header("Zu Favoriten hinzufügen", d.station.name)
                    Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                        lists.forEachIndexed { i, l ->
                            val inList = l.stations.any { it.id == d.station.id }
                            MenuItem(
                                l.name, if (inList) G.Check else G.Plus,
                                first = i == 0,
                                tint = if (inList) RF.Accent else null,
                                trailing = "${l.stations.size}",
                            ) { vm.favorites.toggle(l.id, d.station) }
                        }
                    }
                    MenuItem("Neue Liste …", G.Plus) { vm.promptNewList(d.station) }
                    MenuItem("Fertig", G.Check, onClick = close)
                }

                is DialogState.StationOptions -> {
                    val list = lists.firstOrNull { it.id == d.listId }
                    Header(d.station.name, list?.name.orEmpty())
                    MenuItem("Abspielen", G.Play, first = true) { close(); vm.play(d.station, d.listId) }
                    MenuItem("Mediathek öffnen", G.List) { vm.openMediathek(d.station) }
                    MenuItem("Nach vorne", G.Left) { vm.favorites.move(d.listId, d.station.id, -1) }
                    MenuItem("Nach hinten", G.Right) { vm.favorites.move(d.listId, d.station.id, 1) }
                    MenuItem("Zu weiterer Liste …", G.Plus) { vm.dialog = DialogState.AddToList(d.station) }
                    MenuItem("Aus Liste entfernen", G.Trash, tint = RF.Accent) { vm.favorites.remove(d.listId, d.station.id); close() }
                }

                is DialogState.ListOptions -> {
                    Header(d.list.name, "${d.list.stations.size} Sender")
                    MenuItem("Umbenennen", G.Edit, first = true) { vm.promptRename(d.list) }
                    MenuItem("Liste löschen", G.Trash, tint = RF.Accent) { vm.deleteList(d.list); close() }
                    MenuItem("Abbrechen", G.Left, onClick = close)
                }

                is DialogState.Update -> UpdateContent(vm, d, close)

                is DialogState.TextInput -> TextInputContent(d, onCancel = close) { text ->
                    close()
                    d.onDone(text)
                }
            }
        }
    }
}

@Composable
private fun Header(title: String, sub: String) {
    Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (sub.isNotBlank()) Text(sub, fontSize = 13.sp, color = RF.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun MenuItem(
    text: String,
    glyph: G,
    first: Boolean = false,
    tint: Color? = null,
    trailing: String? = null,
    onClick: () -> Unit,
) {
    val fr = remember { FocusRequester() }
    if (first) LaunchedEffect(Unit) { delay(50); runCatching { fr.requestFocus() } }
    FocusSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().focusRequester(fr),
        shape = RoundedCornerShape(12.dp),
        focusedScale = 1.02f,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Glyph(glyph, 16.dp, tint ?: androidx.tv.material3.LocalContentColor.current)
            Spacer(Modifier.width(14.dp))
            Text(text, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (trailing != null) Text(trailing, fontSize = 13.sp, color = RF.Faint)
        }
    }
}

@Composable
private fun TextInputContent(d: DialogState.TextInput, onCancel: () -> Unit, onConfirm: (String) -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(d.initial, TextRange(d.initial.length))) }
    var focused by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { fr.requestFocus() }
        keyboard?.show()
    }
    Header(d.title, "")
    BasicTextField(
        value = value,
        onValueChange = { value = it },
        singleLine = true,
        textStyle = TextStyle(color = RF.Text, fontSize = 18.sp),
        cursorBrush = SolidColor(RF.Accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onConfirm(value.text) }, onSearch = { onConfirm(value.text) }),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(fr)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyUp) return@onPreviewKeyEvent false
                when (e.key.nativeKeyCode) {
                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> { focusManager.moveFocus(FocusDirection.Down); true }
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER -> { keyboard?.show(); true }
                    AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> { onConfirm(value.text); true }
                    else -> false
                }
            }
            .clip(RoundedCornerShape(12.dp))
            .background(RF.Bg)
            .border(2.dp, if (focused) RF.Accent else RF.Text.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    )
    Spacer(Modifier.height(18.dp))
    Row {
        Pill(d.confirm, onClick = { onConfirm(value.text) }, glyph = G.Check, selected = true)
        Spacer(Modifier.width(8.dp))
        Pill("Abbrechen", onClick = onCancel)
    }
}

@Composable
private fun UpdateContent(vm: MainViewModel, d: DialogState.Update, close: () -> Unit) {
    val current = vm.updater.currentVersion
    val info = d.info
    when {
        d.checking -> Header("Nach Updates suchen", "Frage GitHub …")
        info == null -> {
            Header("RadioFire v$current", d.message.orEmpty())
            MenuItem("OK", G.Check, first = true, onClick = close)
        }
        else -> {
            Header("Update verfügbar", "v$current  →  v${info.version}")
            val notes = info.notes.lines().map { it.replace("*", "").replace("`", "").trim() }
                .filter { it.isNotBlank() }.take(4).joinToString("\n")
            if (notes.isNotBlank()) {
                Text(notes, fontSize = 13.sp, color = RF.Dim, lineHeight = 18.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(14.dp))
            }
            val p = vm.updateProgress
            if (p == null) d.message?.let {
                Text(it, fontSize = 13.sp, color = RF.Accent)
                Spacer(Modifier.height(12.dp))
            }
            if (p != null) {
                Text("Lade Update … ${(p * 100).toInt()} %", fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.layout.Box(
                    Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(RF.Text.copy(alpha = 0.12f))
                ) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(4.dp).background(RF.Accent)
                    )
                }
            } else {
                MenuItem("Jetzt aktualisieren", G.Check, first = true) { vm.startUpdate(info) }
                MenuItem("Später", G.Left, onClick = close)
                MenuItem("Diese Version überspringen", G.Trash) { vm.skipUpdate(info) }
            }
        }
    }
}
