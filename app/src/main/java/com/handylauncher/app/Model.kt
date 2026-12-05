package com.handylauncher.app

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

/** Anzahl Knöpfe pro Ordner. */
const val SLOTS = 4

/**
 * Baumstruktur des Launchers, wie ein Dateisystem:
 * Apps sind "Dateien", Ordner enthalten genau [SLOTS] Einträge.
 */
sealed interface Node {
    data object Empty : Node
    data class App(val pkg: String, val cls: String, val label: String) : Node
    data class Folder(val name: String, val children: List<Node>) : Node
}

fun emptyFolder(name: String) = Node.Folder(name, List(SLOTS) { Node.Empty })

/** Ordner am Pfad (Liste von Knopf-Indizes ab Root). Ungültige Pfade enden beim letzten gültigen Ordner. */
fun Node.Folder.folderAt(path: List<Int>): Node.Folder {
    var current = this
    for (i in path) current = current.children.getOrNull(i) as? Node.Folder ?: return current
    return current
}

/** Ersetzt im Ordner am [path] den Knopf [index] durch [node]. */
fun Node.Folder.replaceAt(path: List<Int>, index: Int, node: Node): Node.Folder {
    if (path.isEmpty()) {
        return copy(children = children.toMutableList().also { it[index] = node })
    }
    val head = path.first()
    val child = children[head] as? Node.Folder ?: return this
    return copy(children = children.toMutableList().also { it[head] = child.replaceAt(path.drop(1), index, node) })
}

/** Entfernt Apps, die nicht mehr installiert sind, und aktualisiert Namen. */
fun Node.refreshApps(lookup: (Node.App) -> Node.App?): Node = when (this) {
    is Node.App -> lookup(this) ?: Node.Empty
    is Node.Folder -> copy(children = children.map { it.refreshApps(lookup) })
    Node.Empty -> this
}

fun Node.toJson(): JSONObject = when (this) {
    Node.Empty -> JSONObject().put("t", "e")
    is Node.App -> JSONObject().put("t", "a").put("pkg", pkg).put("cls", cls).put("label", label)
    is Node.Folder -> JSONObject().put("t", "f").put("name", name)
        .put("children", JSONArray().apply { children.forEach { put(it.toJson()) } })
}

fun nodeFromJson(o: JSONObject): Node = when (o.optString("t")) {
    "a" -> Node.App(o.getString("pkg"), o.getString("cls"), o.optString("label"))
    "f" -> {
        val arr = o.optJSONArray("children")
        Node.Folder(o.optString("name"), List(SLOTS) { i ->
            if (arr != null && i < arr.length()) nodeFromJson(arr.getJSONObject(i)) else Node.Empty
        })
    }
    else -> Node.Empty
}

// ---------------------------------------------------------------- Einstellungen

/**
 * Farbe aus Farbton (0–360), Sättigung (0 = weiß, 1 = voll bunt) und Durchsichtigkeit
 * (0 = deckend, 1 = unsichtbar). Auf dem schwarzen Hintergrund wirkt Durchsichtigkeit wie Helligkeit.
 */
data class HsvColor(val hue: Float, val sat: Float, val transparency: Float) {
    fun toColor(): Color = Color.hsv(hue.coerceIn(0f, 360f), sat.coerceIn(0f, 1f), 1f, 1f - transparency.coerceIn(0f, 1f))

    fun toJson(): JSONObject = JSONObject().put("h", hue.toDouble()).put("s", sat.toDouble()).put("t", transparency.toDouble())

    companion object {
        val WHITE = HsvColor(0f, 0f, 0f)
        val BLACK = HsvColor(0f, 0f, 1f)
        fun fromJson(o: JSONObject?, fallback: HsvColor) = if (o == null) fallback else
            HsvColor(o.optDouble("h", 0.0).toFloat(), o.optDouble("s", 0.0).toFloat(), o.optDouble("t", 0.0).toFloat())
    }
}

enum class ButtonKind(val title: String) {
    APP("App-Knöpfe"),
    FOLDER("Ordner-Knöpfe"),
    EMPTY("Leere Knöpfe"),
    BACK("Zurück-Knopf"),
}

enum class ColorPart(val title: String) { TEXT("Schrift"), FILL("Füllung"), BORDER("Rand") }

data class ButtonStyle(val text: HsvColor, val fill: HsvColor, val border: HsvColor) {
    operator fun get(part: ColorPart) = when (part) {
        ColorPart.TEXT -> text
        ColorPart.FILL -> fill
        ColorPart.BORDER -> border
    }

    fun with(part: ColorPart, c: HsvColor) = when (part) {
        ColorPart.TEXT -> copy(text = c)
        ColorPart.FILL -> copy(fill = c)
        ColorPart.BORDER -> copy(border = c)
    }

    companion object {
        val DEFAULT = ButtonStyle(text = HsvColor.WHITE, fill = HsvColor.BLACK, border = HsvColor.WHITE)
    }
}

enum class TextSize(val title: String, val min: Float, val max: Float, val default: Float) {
    BUTTON("Knopf-Text", 12f, 48f, 24f),
    CLOCK("Uhrzeit", 32f, 140f, 80f),
    DATE("Datum", 12f, 48f, 22f),
    LIST("App-Liste", 14f, 40f, 22f),
}

data class LauncherSettings(
    val sizes: Map<TextSize, Float> = TextSize.entries.associateWith { it.default },
    val styles: Map<ButtonKind, ButtonStyle> = ButtonKind.entries.associateWith { ButtonStyle.DEFAULT },
    /** Pfad der Schriftdatei, leer = Android-Standardschrift. */
    val font: String = "",
) {
    fun size(s: TextSize) = sizes[s] ?: s.default
    fun style(k: ButtonKind) = styles[k] ?: ButtonStyle.DEFAULT

    fun toJson(): JSONObject {
        val sz = JSONObject().apply { TextSize.entries.forEach { put(it.name, size(it).toDouble()) } }
        val st = JSONObject().apply {
            ButtonKind.entries.forEach { k ->
                val s = style(k)
                put(k.name, JSONObject().put("text", s.text.toJson()).put("fill", s.fill.toJson()).put("border", s.border.toJson()))
            }
        }
        return JSONObject().put("sizes", sz).put("styles", st).put("font", font)
    }

    companion object {
        fun fromJson(o: JSONObject): LauncherSettings {
            val sz = o.optJSONObject("sizes")
            val st = o.optJSONObject("styles")
            return LauncherSettings(
                sizes = TextSize.entries.associateWith { (sz?.optDouble(it.name, it.default.toDouble()) ?: it.default.toDouble()).toFloat() },
                styles = ButtonKind.entries.associateWith { k ->
                    val s = st?.optJSONObject(k.name)
                    val d = ButtonStyle.DEFAULT
                    ButtonStyle(
                        text = HsvColor.fromJson(s?.optJSONObject("text"), d.text),
                        fill = HsvColor.fromJson(s?.optJSONObject("fill"), d.fill),
                        border = HsvColor.fromJson(s?.optJSONObject("border"), d.border),
                    )
                },
                font = o.optString("font", ""),
            )
        }
    }
}
