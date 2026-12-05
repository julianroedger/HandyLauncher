package com.handylauncher.app

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

sealed interface Screen {
    data object Folder : Screen
    data class Config(val index: Int) : Screen
    data object Settings : Screen
    data object AppList : Screen
}

class MainActivity : ComponentActivity() {
    private lateinit var store: Store

    private var tree by mutableStateOf(emptyFolder(""))
    private var settings by mutableStateOf(LauncherSettings())
    private var apps by mutableStateOf(emptyList<AppEntry>())
    private var path by mutableStateOf(emptyList<Int>())
    private var screen by mutableStateOf<Screen>(Screen.Folder)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideStatusBar()
        store = Store(this)
        tree = store.loadTree()
        settings = store.loadSettings()

        setContent {
            LauncherUi(
                tree = tree,
                path = path,
                screen = screen,
                settings = settings,
                apps = apps,
                onButtonClick = ::onButtonClick,
                onButtonLongClick = { screen = Screen.Config(it) },
                onUp = { if (path.isNotEmpty()) path = path.dropLast(1) },
                onOpenSettings = { screen = Screen.Settings },
                onOpenAppList = { screen = Screen.AppList },
                onLaunch = { launchApp(this, Node.App(it.pkg, it.cls, it.label)) },
                onCloseOverlay = { screen = Screen.Folder },
                onAssign = ::assign,
                onSettingsChange = {
                    settings = it
                    store.saveSettings(it)
                },
                onOpenDefaultLauncher = {
                    runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
                },
                onPullDown = ::expandNotifications,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        hideStatusBar()
        refreshApps()
    }

    override fun onStop() {
        super.onStop()
        // Wer den Launcher verlässt (App gestartet, Bildschirm aus …), landet danach wieder auf dem Homescreen.
        path = emptyList()
        screen = Screen.Folder
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home-Geste innerhalb des Launchers: bewusst nichts tun.
    }

    private fun hideStatusBar() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    /** Öffnet das Android-Schnellmenü (gleicher Weg wie bei OLauncher, benötigt EXPAND_STATUS_BAR). */
    @SuppressLint("WrongConstant")
    private fun expandNotifications() {
        runCatching {
            val service = getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(service)
        }
    }

    private fun onButtonClick(index: Int) {
        when (val node = tree.folderAt(path).children[index]) {
            Node.Empty -> screen = Screen.Config(index)
            is Node.Folder -> path = path + index
            is Node.App -> if (!launchApp(this, node)) {
                updateTree(tree.replaceAt(path, index, Node.Empty))
            }
        }
    }

    /** Belegt Knopf [index] im aktuellen Ordner neu und kehrt in den Ordner zurück. */
    private fun assign(index: Int, node: Node) {
        updateTree(tree.replaceAt(path, index, node))
        screen = Screen.Folder
    }

    private fun updateTree(newTree: Node.Folder) {
        tree = newTree
        store.saveTree(newTree)
    }

    private fun refreshApps() {
        val list = loadApps(this)
        apps = list
        if (list.isEmpty()) return
        val byComponent = list.associateBy { it.pkg to it.cls }
        val byPackage = list.groupBy { it.pkg }
        val refreshed = tree.refreshApps { app ->
            val entry = byComponent[app.pkg to app.cls] ?: byPackage[app.pkg]?.firstOrNull()
            when {
                entry != null -> Node.App(entry.pkg, entry.cls, entry.label)
                isPackageInstalled(this, app.pkg) -> app // z. B. gerade im Update
                else -> null
            }
        } as Node.Folder
        if (refreshed != tree) updateTree(refreshed)
    }
}
