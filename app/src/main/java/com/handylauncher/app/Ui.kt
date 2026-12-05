package com.handylauncher.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlin.math.roundToInt

// Feste Aufteilung des Bildschirms, damit die 4 Knöpfe überall an derselben Stelle sind.
private const val HEADER_WEIGHT = 3f
private const val GRID_WEIGHT = 5f
private const val BACK_WEIGHT = 1f
private val GAP = 6.dp
private val SHAPE = RoundedCornerShape(10.dp)
private val DANGER_RED = Color(0xFFD32F2F)
private val White = Color.White

private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")
private val dateFormat = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LauncherUi(
    tree: Node.Folder,
    path: List<Int>,
    screen: Screen,
    settings: LauncherSettings,
    apps: List<AppEntry>,
    onButtonClick: (Int) -> Unit,
    onButtonLongClick: (Int) -> Unit,
    onUp: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAppList: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onCloseOverlay: () -> Unit,
    onAssign: (Int, Node) -> Unit,
    onSettingsChange: (LauncherSettings) -> Unit,
    onOpenDefaultLauncher: () -> Unit,
    onPullDown: () -> Unit,
) {
    // Zurück-Geste: eine Ebene hoch. Auf dem Homescreen passiert nichts.
    BackHandler(enabled = true) {
        if (screen is Screen.Folder) onUp() else onCloseOverlay()
    }

    val typography = remember(settings.font) { typographyWith(fontFamilyOf(settings.font)) }
    MaterialTheme(
        colorScheme = darkColorScheme(primary = White, background = Color.Black, surface = Color.Black),
        typography = typography,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .pullDownFromTop(onPullDown)
                .background(Color.Black)
                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            val folder = tree.folderAt(path)
            when (screen) {
                Screen.Folder -> FolderScreen(folder, path.isNotEmpty(), settings, onButtonClick, onButtonLongClick, onUp, onOpenSettings, onOpenAppList)
                is Screen.Config -> ConfigScreen(folder.children[screen.index], settings, apps, onCloseOverlay) { onAssign(screen.index, it) }
                Screen.Settings -> SettingsScreen(settings, onSettingsChange, onOpenDefaultLauncher, onCloseOverlay)
                Screen.AppList -> AppListScreen(settings, apps, onLaunch, onCloseOverlay)
            }
        }
    }
}

/**
 * Wisch nach unten, der im oberen Bildschirmbereich beginnt, öffnet das Android-Schnellmenü.
 * Nötig, weil bei ausgeblendeter Statusleiste der System-Wisch nur die Statusleiste einblendet.
 */
private fun Modifier.pullDownFromTop(onPullDown: () -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (down.position.y > size.height * 0.12f) return@awaitEachGesture
        val threshold = 80.dp.toPx()
        var triggered = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            val d = change.position - down.position
            if (!triggered && d.y > threshold && d.y > 2 * abs(d.x)) {
                triggered = true
                onPullDown()
            }
            if (!change.pressed) break
        }
    }
}

// ------------------------------------------------------------------ Ordner

@Composable
private fun ColumnScope.FolderScreen(
    folder: Node.Folder,
    showBack: Boolean,
    settings: LauncherSettings,
    onClick: (Int) -> Unit,
    onLongClick: (Int) -> Unit,
    onUp: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAppList: () -> Unit,
) {
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(1000 - System.currentTimeMillis() % 1000)
        }
    }
    // Versteckter Zugang zu den Einstellungen: Tippen auf Uhrzeit/Datum.
    Column(
        Modifier
            .weight(HEADER_WEIGHT)
            .fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOpenSettings)
            .padding(horizontal = 8.dp, vertical = 16.dp),
    ) {
        Text(now.format(clockFormat), color = White, fontSize = settings.size(TextSize.CLOCK).sp, lineHeight = settings.size(TextSize.CLOCK).sp)
        Text(now.format(dateFormat), color = White, fontSize = settings.size(TextSize.DATE).sp)
    }

    Column(Modifier.weight(GRID_WEIGHT), verticalArrangement = Arrangement.spacedBy(GAP)) {
        for (row in 0 until 2) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(GAP)) {
                for (col in 0 until 2) {
                    val i = row * 2 + col
                    val node = folder.children[i]
                    val (text, kind) = when (node) {
                        Node.Empty -> "" to ButtonKind.EMPTY
                        is Node.App -> node.label to ButtonKind.APP
                        is Node.Folder -> node.name to ButtonKind.FOLDER
                    }
                    LauncherButton(
                        text = text,
                        style = settings.style(kind),
                        textSize = settings.size(TextSize.BUTTON),
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onClick = { onClick(i) },
                        onLongClick = { onLongClick(i) },
                    )
                }
            }
        }
    }

    // Unterster Streifen: in Unterordnern ZURÜCK, auf dem Homescreen die App-Liste.
    if (showBack) BackSlot(settings, onClick = onUp)
    else BackSlot(settings, text = "APP-LISTE", kind = ButtonKind.FOLDER, onClick = onOpenAppList)
}

// ---------------------------------------------------------------- App-Liste

/** Alphabetische Liste aller Apps für selten genutzte Apps ohne eigenen Knopf. */
@Composable
private fun ColumnScope.AppListScreen(
    settings: LauncherSettings,
    apps: List<AppEntry>,
    onLaunch: (AppEntry) -> Unit,
    onBack: () -> Unit,
) {
    Box(Modifier.weight(HEADER_WEIGHT).fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp)) {
        Text("APPS", color = White, fontSize = 34.sp)
    }
    LazyColumn(Modifier.weight(GRID_WEIGHT).fillMaxWidth()) {
        items(apps, key = { it.pkg + "/" + it.cls }) { app ->
            Text(
                text = app.label,
                color = White,
                fontSize = settings.size(TextSize.LIST).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onLaunch(app) }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            )
        }
    }
    BackSlot(settings, onClick = onBack)
}

/** Unterster Streifen: standardmäßig der ZURÜCK-Knopf. */
@Composable
private fun ColumnScope.BackSlot(
    settings: LauncherSettings,
    text: String = "ZURÜCK",
    kind: ButtonKind = ButtonKind.BACK,
    onClick: () -> Unit,
) {
    Spacer(Modifier.height(GAP))
    LauncherButton(
        text = text,
        style = settings.style(kind),
        textSize = settings.size(TextSize.BUTTON),
        modifier = Modifier.weight(BACK_WEIGHT).fillMaxWidth(),
        onClick = onClick,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LauncherButton(
    text: String,
    style: ButtonStyle,
    textSize: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier
            .clip(SHAPE)
            .background(style.fill.toColor())
            .border(2.dp, style.border.toColor(), SHAPE)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick?.let { action ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        action()
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = style.text.toColor(),
            fontSize = textSize.sp,
            lineHeight = (textSize * 1.15f).sp,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(10.dp),
        )
    }
}

// ------------------------------------------------------------- Konfiguration

@Composable
private fun ColumnScope.ConfigScreen(
    current: Node,
    settings: LauncherSettings,
    apps: List<AppEntry>,
    onBack: () -> Unit,
    onPick: (Node) -> Unit,
) {
    var askName by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }

    Box(Modifier.weight(HEADER_WEIGHT).fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp)) {
        Text("KONFIGURATION", color = White, fontSize = 34.sp)
    }

    Row(Modifier.weight(GRID_WEIGHT), horizontalArrangement = Arrangement.spacedBy(GAP)) {
        LazyColumn(Modifier.weight(1f).fillMaxHeight()) {
            items(apps, key = { it.pkg + "/" + it.cls }) { app ->
                Text(
                    text = app.label,
                    color = White,
                    fontSize = settings.size(TextSize.LIST).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(Node.App(app.pkg, app.cls, app.label)) }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                )
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(GAP)) {
            LauncherButton(
                text = "ORDNER",
                style = settings.style(ButtonKind.FOLDER),
                textSize = settings.size(TextSize.BUTTON),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onClick = { askName = true },
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(SHAPE)
                    .background(DANGER_RED)
                    .clickable { askDelete = true },
                contentAlignment = Alignment.Center,
            ) {
                Text("LÖSCHEN", color = White, fontSize = settings.size(TextSize.BUTTON).sp, modifier = Modifier.padding(10.dp))
            }
        }
    }

    BackSlot(settings, onClick = onBack)

    if (askName) {
        FolderNameDialog(
            initial = (current as? Node.Folder)?.name.orEmpty(),
            onDismiss = { askName = false },
            onConfirm = { name ->
                askName = false
                // War der Knopf schon ein Ordner, bleibt sein Inhalt erhalten.
                onPick(if (current is Node.Folder) current.copy(name = name) else emptyFolder(name))
            },
        )
    }

    if (askDelete) {
        val detail = when (current) {
            is Node.Folder -> "Ordner „${current.name}“ und sein Inhalt werden gelöscht."
            is Node.App -> "„${current.label}“ wird von diesem Knopf entfernt."
            Node.Empty -> "Der Knopf ist bereits leer."
        }
        DialogFrame(onDismiss = { askDelete = false }) {
            Text("Bist du sicher?", color = White, fontSize = 22.sp)
            Text(detail, color = White, fontSize = 18.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DialogAction("ABBRECHEN") { askDelete = false }
                DialogAction("LÖSCHEN") {
                    askDelete = false
                    onPick(Node.Empty)
                }
            }
        }
    }
}

/** Schwarzer Dialog mit weißem Rand, wie alle Abfragen im Launcher. */
@Composable
private fun DialogFrame(onDismiss: () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(SHAPE)
                .background(Color.Black)
                .border(2.dp, White, SHAPE)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

@Composable
private fun FolderNameDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val focus = remember { FocusRequester() }
    val confirm = { if (value.text.isNotBlank()) onConfirm(value.text.trim()) }

    DialogFrame(onDismiss) {
        Text("Ordnername", color = White, fontSize = 22.sp)
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = White, fontSize = 20.sp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { confirm() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = White,
                unfocusedBorderColor = Color.Gray,
                cursorColor = White,
            ),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            DialogAction("ABBRECHEN", onDismiss)
            DialogAction("OK", confirm)
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun DialogAction(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = White,
        fontSize = 18.sp,
        modifier = Modifier.clip(SHAPE).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

// ------------------------------------------------------------- Einstellungen

@Composable
private fun ColumnScope.SettingsScreen(
    settings: LauncherSettings,
    onChange: (LauncherSettings) -> Unit,
    onOpenDefaultLauncher: () -> Unit,
    onBack: () -> Unit,
) {
    var expanded by remember { mutableStateOf<Pair<ButtonKind, ColorPart>?>(null) }
    var fontsExpanded by remember { mutableStateOf(false) }
    val fonts = remember { loadSystemFonts() }

    LazyColumn(Modifier.weight(HEADER_WEIGHT + GRID_WEIGHT).fillMaxWidth().padding(horizontal = 8.dp)) {
        item { Text("EINSTELLUNGEN", color = White, fontSize = 34.sp, modifier = Modifier.padding(top = 16.dp, bottom = 24.dp)) }

        item { SectionTitle("SCHRIFTGRÖSSE") }
        items(TextSize.entries) { ts ->
            val v = settings.size(ts)
            LabeledSlider(
                label = ts.title,
                valueText = "${v.roundToInt()}",
                value = v,
                range = ts.min..ts.max,
                onChange = { onChange(settings.copy(sizes = settings.sizes + (ts to it.roundToInt().toFloat()))) },
            )
        }

        item(key = "font") {
            val current = fonts.firstOrNull { it.path == settings.font } ?: DEFAULT_FONT
            Row(
                Modifier.fillMaxWidth().clickable { fontsExpanded = !fontsExpanded }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Font", color = White, fontSize = 18.sp, modifier = Modifier.weight(1f))
                Text(current.name, color = White, fontSize = 18.sp)
            }
        }
        if (fontsExpanded) {
            items(fonts, key = { "font-" + it.path }) { font ->
                val selected = font.path == settings.font
                Text(
                    text = font.name,
                    color = White,
                    fontSize = 20.sp,
                    fontFamily = fontFamilyOf(font.path),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(start = 12.dp, top = 2.dp, bottom = 2.dp)
                        .fillMaxWidth()
                        .clip(SHAPE)
                        .border(2.dp, if (selected) White else Color.Transparent, SHAPE)
                        .clickable { onChange(settings.copy(font = font.path)) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }

        item { SectionTitle("FARBEN") }
        for (kind in ButtonKind.entries) {
            item(key = "kind-$kind") {
                Text(kind.title, color = White, fontSize = 20.sp, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
                LauncherButton(
                    text = if (kind == ButtonKind.BACK) "ZURÜCK" else if (kind == ButtonKind.EMPTY) "" else "Beispiel",
                    style = settings.style(kind),
                    textSize = settings.size(TextSize.BUTTON),
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                    onClick = {},
                )
            }
            for (part in ColorPart.entries) {
                item(key = "color-$kind-$part") {
                    val style = settings.style(kind)
                    ColorRow(
                        title = part.title,
                        color = style[part],
                        expanded = expanded == (kind to part),
                        onToggle = { expanded = if (expanded == (kind to part)) null else kind to part },
                        onChange = { onChange(settings.copy(styles = settings.styles + (kind to style.with(part, it)))) },
                    )
                }
            }
        }

        item {
            Box(
                Modifier
                    .padding(top = 40.dp, bottom = 24.dp)
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(SHAPE)
                    .background(DANGER_RED)
                    .clickable(onClick = onOpenDefaultLauncher),
                contentAlignment = Alignment.Center,
            ) {
                Text("ZUM STANDARD-LAUNCHER", color = White, fontSize = 20.sp)
            }
        }
    }

    BackSlot(settings, onClick = onBack)
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = White, fontSize = 24.sp, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    track: Brush? = null,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = White, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Text(valueText, color = White, fontSize = 18.sp)
        }
        if (track != null) {
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).clip(SHAPE).background(track))
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = White,
                activeTrackColor = White,
                inactiveTrackColor = Color.DarkGray,
            ),
        )
    }
}

private val hueBrush = Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) })

@Composable
private fun ColorRow(
    title: String,
    color: HsvColor,
    expanded: Boolean,
    onToggle: () -> Unit,
    onChange: (HsvColor) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, color = White, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Box(Modifier.size(32.dp).clip(SHAPE).background(color.toColor()).border(1.dp, Color.Gray, SHAPE))
        }
        if (expanded) {
            Column(Modifier.padding(start = 12.dp, bottom = 12.dp)) {
                LabeledSlider("Farbton", "${color.hue.roundToInt()}°", color.hue, 0f..360f, { onChange(color.copy(hue = it)) }, track = hueBrush)
                LabeledSlider("Sättigung", "${(color.sat * 100).roundToInt()} %", color.sat, 0f..1f, { onChange(color.copy(sat = it)) })
                LabeledSlider("Durchsichtigkeit", "${(color.transparency * 100).roundToInt()} %", color.transparency, 0f..1f, { onChange(color.copy(transparency = it)) })
            }
        }
    }
}
