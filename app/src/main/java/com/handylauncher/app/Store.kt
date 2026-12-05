package com.handylauncher.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import org.json.JSONObject
import java.text.Collator
import java.util.Locale

/** Speichert Knopf-Baum und Einstellungen lokal auf dem Gerät. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    fun loadTree(): Node.Folder = runCatching {
        nodeFromJson(JSONObject(prefs.getString("tree", null)!!)) as Node.Folder
    }.getOrDefault(emptyFolder(""))

    fun saveTree(tree: Node.Folder) = prefs.edit().putString("tree", tree.toJson().toString()).apply()

    fun loadSettings(): LauncherSettings = runCatching {
        LauncherSettings.fromJson(JSONObject(prefs.getString("settings", null)!!))
    }.getOrDefault(LauncherSettings())

    fun saveSettings(s: LauncherSettings) = prefs.edit().putString("settings", s.toJson().toString()).apply()
}

data class AppEntry(val label: String, val pkg: String, val cls: String)

/** Alle startbaren Apps außer dem Launcher selbst, alphabetisch sortiert. */
fun loadApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val collator = Collator.getInstance(Locale.GERMAN).apply { strength = Collator.PRIMARY }
    @Suppress("DEPRECATION")
    return pm.queryIntentActivities(intent, 0)
        .filter { it.activityInfo.packageName != context.packageName }
        .map { AppEntry(it.loadLabel(pm).toString().trim(), it.activityInfo.packageName, it.activityInfo.name) }
        .distinctBy { it.pkg to it.cls }
        .sortedWith(compareBy(collator) { it.label })
}

fun launchApp(context: Context, app: Node.App): Boolean {
    val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
    val direct = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        .setClassName(app.pkg, app.cls).addFlags(flags)
    try {
        context.startActivity(direct)
        return true
    } catch (_: ActivityNotFoundException) {
    } catch (_: SecurityException) {
    }
    val fallback = context.packageManager.getLaunchIntentForPackage(app.pkg) ?: return false
    return runCatching { context.startActivity(fallback.addFlags(flags)) }.isSuccess
}

fun isPackageInstalled(context: Context, pkg: String): Boolean = try {
    context.packageManager.getPackageInfo(pkg, 0)
    true
} catch (_: PackageManager.NameNotFoundException) {
    false
}
