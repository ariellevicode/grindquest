package app.grindquest.watch

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import app.grindquest.common.RestAlarm
import app.grindquest.common.actions
import app.grindquest.common.grind
import app.grindquest.common.live
import app.grindquest.ui.LocalFonts
import app.grindquest.ui.WatchApp
import app.grindquest.ui.fontsFrom

class MainActivity : ComponentActivity() {
    private var visit by mutableIntStateOf(0)
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val quest = grind.quest
        val fonts = fontsFrom(assets)
        setContent {
            val today = quest.live(visit)
            val haptics = LocalHapticFeedback.current
            val actions = remember { quest.actions(feel = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }) }
            // Asked when it first matters: the watch can only show that a rest is over with a yes.
            val training = today.gym.live != null
            LaunchedEffect(training) {
                if (training && Build.VERSION.SDK_INT >= 33 && !RestAlarm.allowed(this@MainActivity) && !quest.local(ASKED, false)) {
                    quest.setLocal(ASKED, true)
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            CompositionLocalProvider(LocalFonts provides fonts) { WatchApp(today, actions) }
        }
    }

    override fun onResume() {
        super.onResume()
        visit++
        grind.rest.inView = true
    }

    override fun onPause() {
        super.onPause()
        grind.rest.inView = false
    }

    private companion object { const val ASKED = "askedNotifications" }
}
