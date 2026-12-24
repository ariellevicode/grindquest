package app.grindquest.watch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import app.grindquest.common.actions
import app.grindquest.common.grind
import app.grindquest.common.live
import app.grindquest.ui.LocalFonts
import app.grindquest.ui.WatchApp
import app.grindquest.ui.fontsFrom

class MainActivity : ComponentActivity() {
    private var visit by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val quest = grind.quest
        val fonts = fontsFrom(assets)
        setContent {
            val today = quest.live(visit)
            val haptics = LocalHapticFeedback.current
            val actions = remember { quest.actions { haptics.performHapticFeedback(HapticFeedbackType.LongPress) } }
            CompositionLocalProvider(LocalFonts provides fonts) { WatchApp(today, actions) }
        }
    }

    override fun onResume() {
        super.onResume()
        visit++
    }
}
