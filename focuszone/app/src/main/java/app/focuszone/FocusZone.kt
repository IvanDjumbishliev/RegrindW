package app.focuszone

import android.app.Activity
import android.content.Intent

/** Entry point for the host app. */
object FocusZone {
    @JvmStatic
    fun open(activity: Activity) {
        activity.startActivity(Intent(activity, MainActivity::class.java))
    }
}
