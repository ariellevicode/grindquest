package app.grindquest.phone

import app.grindquest.common.GrindApp

class PhoneApplication : GrindApp() {
    lateinit var health: Health
        private set
    lateinit var reminder: Reminder
        private set

    override fun ready() {
        health = Health(this, quest)
        reminder = Reminder(this, quest)
        quest.onChange(reminder::update)
        reminder.update()
        HealthWorker.schedule(this)
    }
}
