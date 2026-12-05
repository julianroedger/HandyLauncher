package com.handylauncher.app

import android.graphics.Typeface
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import java.io.File
import java.text.Collator
import java.util.Locale

/** Eine Schrift des Systems. [path] leer = Android-Standardschrift. */
data class SystemFont(val name: String, val path: String)

val DEFAULT_FONT = SystemFont("Standard", "")

private val FONT_DIRS = listOf("/system/fonts", "/product/fonts")

/**
 * Alle Schriftfamilien aus den System-Ordnern, eine Datei pro Familie (bevorzugt "Regular").
 * Noto-Schriften für andere Schriftsysteme werden ausgelassen, nur Noto Serif bleibt.
 */
fun loadSystemFonts(): List<SystemFont> {
    val files = FONT_DIRS.flatMap { File(it).listFiles()?.toList().orEmpty() }
        .filter { it.isFile && (it.extension.equals("ttf", true) || it.extension.equals("otf", true)) }
    val families = files.groupBy { it.nameWithoutExtension.substringBefore('-') }
        .filterKeys { !it.startsWith("Noto") || it == "NotoSerif" }
    val collator = Collator.getInstance(Locale.GERMAN).apply { strength = Collator.PRIMARY }
    val fonts = families.mapNotNull { (family, list) ->
        val file = list.firstOrNull { it.nameWithoutExtension == "$family-Regular" }
            ?: list.firstOrNull { it.nameWithoutExtension == family }
            ?: list.minByOrNull { it.name }
            ?: return@mapNotNull null
        if (typefaceOf(file.path) == null) return@mapNotNull null
        SystemFont(splitCamelCase(family), file.path)
    }.distinctBy { it.name }.sortedWith(compareBy(collator) { it.name })
    return listOf(DEFAULT_FONT) + fonts
}

/** "GoogleSansFlex" -> "Google Sans Flex", "CarroisGothicSC" -> "Carrois Gothic SC". */
private fun splitCamelCase(s: String) = s.replace(Regex("(?<=[a-z])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])"), " ")

private val typefaces = HashMap<String, Typeface?>()

private fun typefaceOf(path: String): Typeface? = typefaces.getOrPut(path) {
    runCatching { Typeface.createFromFile(path) }.getOrNull()
}

fun fontFamilyOf(path: String): FontFamily =
    if (path.isBlank()) FontFamily.Default else typefaceOf(path)?.let { FontFamily(it) } ?: FontFamily.Default

/** Material-Typografie, bei der jede Textart die gewählte Schrift nutzt. */
fun typographyWith(family: FontFamily): Typography {
    val t = Typography()
    fun TextStyle.f() = copy(fontFamily = family)
    return Typography(
        displayLarge = t.displayLarge.f(), displayMedium = t.displayMedium.f(), displaySmall = t.displaySmall.f(),
        headlineLarge = t.headlineLarge.f(), headlineMedium = t.headlineMedium.f(), headlineSmall = t.headlineSmall.f(),
        titleLarge = t.titleLarge.f(), titleMedium = t.titleMedium.f(), titleSmall = t.titleSmall.f(),
        bodyLarge = t.bodyLarge.f(), bodyMedium = t.bodyMedium.f(), bodySmall = t.bodySmall.f(),
        labelLarge = t.labelLarge.f(), labelMedium = t.labelMedium.f(), labelSmall = t.labelSmall.f(),
    )
}
