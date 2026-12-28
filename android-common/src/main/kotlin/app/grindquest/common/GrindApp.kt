package app.grindquest.common

import android.app.Activity
import android.app.Application
import android.content.Context
import app.grindquest.core.FileJournal
import app.grindquest.core.Quest
import java.io.File
import java.util.UUID

/** Holds the one [Quest] of this device. The phone and the watch each add what only they do. */
abstract class GrindApp : Application() {
    lateinit var quest: Quest
        private set
    lateinit var sync: WearSync
        private set
    lateinit var rest: RestAlarm
        private set

    override fun onCreate() {
        super.onCreate()
        quest = Quest(FileJournal(File(filesDir, "journal.jsonl")), deviceId())
        sync = WearSync(this, quest)
        quest.connect(sync)
        sync.start()
        rest = RestAlarm(this, quest, screen, icon)
        quest.onChange(rest::update)
        ready()
    }

    /** The screen a notification opens, and the small picture on it. */
    protected abstract val screen: Class<out Activity>
    protected abstract val icon: Int

    protected abstract fun ready()

    private fun deviceId(): String {
        val prefs = getSharedPreferences("device", Context.MODE_PRIVATE)
        return prefs.getString("id", null) ?: UUID.randomUUID().toString().take(8).also {
            prefs.edit().putString("id", it).commit()
        }
    }
}

val Context.grind: GrindApp get() = applicationContext as GrindApp
