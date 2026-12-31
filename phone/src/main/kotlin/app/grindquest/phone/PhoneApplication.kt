package app.grindquest.phone

import app.grindquest.common.GrindApp
import app.grindquest.core.FoodFinder

class PhoneApplication : GrindApp() {
    lateinit var health: Health
        private set
    lateinit var reminder: Reminder
        private set

    val finder by lazy { FoodFinder(filesDir) }

    override val screen = MainActivity::class.java
    override val icon = R.drawable.ic_small

    override fun ready() {
        health = Health(this, quest)
        reminder = Reminder(this, quest)
        quest.onChange(reminder::update)
        reminder.update()
        HealthWorker.schedule(this)
    }
}
