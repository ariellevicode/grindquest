package app.grindquest.phone

import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView

class PrivacyActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Your data"
        val pad = (24 * resources.displayMetrics.density).toInt()
        val page = TextView(this).apply {
            textSize = 17f
            setPadding(pad, pad, pad, pad)
            text = "grindquest reads your steps and your sleep from Health Connect, to show them next to " +
                "your goals and to work out when to go to bed.\n\n" +
                "It only reads. It never changes or adds health data.\n\n" +
                "What it reads stays on this phone and, if you installed the watch app, on your watch. " +
                "It is not sent anywhere else.\n\n" +
                "You can take the permission back at any time in Health Connect. Removing the app removes its data."
        }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(page) })
    }
}
