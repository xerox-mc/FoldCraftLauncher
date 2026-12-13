package com.tungsten.fcl.xerox

import android.app.Activity
import android.content.Context
import androidx.appcompat.app.AlertDialog
import com.tungsten.fcl.R

/**
 * Explicit user-selected layout profile. No hardware-based auto detection is used.
 */
object XeroxDeviceMode {
    const val PREF_KEY = "xerox_device_mode"
    const val MOBILE = "mobile"
    const val TABLET = "tablet"

    @JvmStatic
    fun isTablet(context: Context): Boolean =
        context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
            .getString(PREF_KEY, MOBILE) == TABLET

    @JvmStatic
    fun showInitialSetupIfNeeded(activity: Activity) {
        val prefs = activity.getSharedPreferences("launcher", Context.MODE_PRIVATE)
        if (prefs.getString(PREF_KEY, null) != null) return
        activity.window.decorView.post {
            if (!activity.isFinishing && !activity.isDestroyed) {
                showChooser(activity, true)
            }
        }
    }

    @JvmStatic
    fun showChooser(activity: Activity) {
        showChooser(activity, false)
    }

    private fun showChooser(activity: Activity, required: Boolean) {
        if (activity.isFinishing || activity.isDestroyed) return
        val prefs = activity.getSharedPreferences("launcher", Context.MODE_PRIVATE)
        val current = prefs.getString(PREF_KEY, null)
        var selected = when (current) {
            TABLET -> 1
            MOBILE -> 0
            else -> -1
        }
        val options = arrayOf(
            activity.getString(R.string.xerox_device_mode_mobile),
            activity.getString(R.string.xerox_device_mode_tablet)
        )
        lateinit var dialog: AlertDialog
        dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.xerox_device_mode_title)
            .setMessage(R.string.xerox_device_mode_message)
            .setSingleChoiceItems(options, selected) { _, which ->
                selected = which
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = true
            }
            .setPositiveButton(R.string.xerox_device_mode_continue) { _, _ ->
                if (selected >= 0) {
                    prefs.edit().putString(PREF_KEY, if (selected == 1) TABLET else MOBILE).apply()
                } else if (required) {
                    showChooser(activity, true)
                }
            }
            .create()
        dialog.setCancelable(!required)
        dialog.setCanceledOnTouchOutside(!required)
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = selected >= 0
    }
}
