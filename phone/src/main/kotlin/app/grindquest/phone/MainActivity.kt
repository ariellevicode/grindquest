package app.grindquest.phone

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.grindquest.common.RestAlarm
import app.grindquest.common.actions
import app.grindquest.common.grind
import app.grindquest.common.live
import app.grindquest.core.Text
import app.grindquest.ui.AppState
import app.grindquest.ui.Bars
import app.grindquest.ui.Extra
import app.grindquest.ui.FoodPage
import app.grindquest.ui.GymPage
import app.grindquest.ui.LocalFonts
import app.grindquest.ui.PhoneApp
import app.grindquest.ui.Tab
import app.grindquest.ui.fontsFrom
import app.grindquest.ui.themeOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

class MainActivity : ComponentActivity() {
    private val app get() = grind as PhoneApplication
    private var visit by mutableIntStateOf(0)
    /** Goes up when a notification about the workout was tapped. */
    private var toWorkout by mutableIntStateOf(0)

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { visit++ }
    private val askHealth = registerForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        app.quest.setLocal(ASKED_HEALTH, true)
        lifecycleScope.launch { app.health.refresh() }
    }

    /** What the camera read, until the screen has it. */
    private var scanned by mutableStateOf<String?>(null)
    private val scan = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { scanned = it.data?.getStringExtra(ScanActivity.CODE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val quest = app.quest
        val fonts = fontsFrom(assets)
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null && !app.reminder.allowed && !quest.local(ASKED_NOTIFICATIONS, false)) {
            quest.setLocal(ASKED_NOTIFICATIONS, true)
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    app.health.refresh()
                    delay(60_000)
                }
            }
        }

        if (savedInstanceState == null) onWorkout(intent)
        setContent {
            val today = quest.live(visit)
            val health by app.health.status.collectAsState()
            var tab by rememberSaveable { mutableStateOf(Tab.Home) }
            var page by rememberSaveable { mutableStateOf(GymPage.HOME) }
            val haptics = LocalHapticFeedback.current
            val actions = remember { quest.actions({ haptics.performHapticFeedback(HapticFeedbackType.LongPress) }, { scan.launch(Intent(this, ScanActivity::class.java)) }) { page = it } }

            val theme = themeOf(today.look)
            val dark = theme.darkTop(tab, page)
            LaunchedEffect(dark, theme) {
                enableEdgeToEdge(bar(dark), bar(theme.darkBottom))
                if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
            }
            LaunchedEffect(toWorkout) { if (toWorkout > 0) { tab = Tab.Workout; page = GymPage.HOME } }
            LaunchedEffect(scanned) {
                scanned?.let { page = FoodPage.of(page).copy(kind = FoodPage.Kind.Code, about = it).toString() }
                scanned = null
            }
            BackHandler(tab != Tab.Home) {
                val food = FoodPage.of(page).previous
                if (tab == Tab.Food && food != null) page = food.toString()
                else if (tab == Tab.Workout && page != GymPage.HOME) page = GymPage.back(page)
                else tab = Tab.Home
            }

            val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
            val connected = health.link == Health.Link.Allowed
            CompositionLocalProvider(LocalFonts provides fonts) {
                PhoneApp(
                    AppState(
                        today = today,
                        tab = tab,
                        page = page,
                        remindersOn = quest.remindersOn,
                        extras = extras(health),
                        stepsHint = if (connected) "No steps yet" else "Set up in Settings",
                        sleepHint = if (connected) "No sleep data yet" else "Set up in Settings",
                        lookNote = "The watch follows. The PC keeps its own choice for now.",
                        version = BuildConfig.VERSION_NAME,
                        finder = app.finder,
                    ),
                    actions,
                    onTab = { if (it == tab) page = GymPage.HOME; tab = it },
                    bars = Bars(top, maxOf(bottom, keyboard), typing = keyboard > bottom),
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        visit++
        app.rest.inView = true
        app.reminder.update() // Someone may just have allowed notifications.
    }

    override fun onPause() {
        super.onPause()
        app.rest.inView = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        onWorkout(intent)
    }

    private fun onWorkout(intent: Intent?) {
        if (intent?.getBooleanExtra(RestAlarm.WORKOUT, false) == true) toWorkout++
    }

    private fun bar(dark: Boolean) = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)

    private fun extras(health: Health.Status): List<Extra> = buildList {
        val asked = app.quest.local(ASKED_HEALTH, false)
        add(
            when (health.link) {
                Health.Link.Missing -> Extra.Button("Samsung Health", "Needs Health Connect from the Play Store", "Get it") {
                    start(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata")))
                }
                Health.Link.NotAllowed ->
                    if (!asked) Extra.Button("Samsung Health", "Not connected yet", "Connect") { askHealth.launch(app.health.wanted()) }
                    else Extra.Button("Samsung Health", "Allow steps and sleep in Health Connect", "Open", ::openHealthConnect)
                Health.Link.Allowed -> {
                    val today = app.quest.today()
                    if (today.steps.total == null && today.sleep.nights.all { it.second == null }) {
                        Extra.Button("Samsung Health", "Nothing yet. In Samsung Health, open Settings, then Health Connect, and turn it on.", "Open", ::openSamsungHealth)
                    } else {
                        val at = health.readAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()) }
                        Extra.Button("Samsung Health", if (at == null) "Connected" else "Connected, read at ${Text.clock(at.hour * 60 + at.minute)}", null) {}
                    }
                }
            },
        )
        if (!app.reminder.allowed) {
            add(Extra.Button("Notifications", "Off, so reminders can't show", "Turn on") {
                start(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            })
        }
    }

    private fun openHealthConnect() = start(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS))

    private fun openSamsungHealth() {
        packageManager.getLaunchIntentForPackage("com.sec.android.app.shealth")?.let(::start) ?: openHealthConnect()
    }

    private fun start(intent: Intent) {
        runCatching { startActivity(intent) }
    }

    private companion object {
        const val ASKED_HEALTH = "askedHealth"
        const val ASKED_NOTIFICATIONS = "askedNotifications"
    }
}
