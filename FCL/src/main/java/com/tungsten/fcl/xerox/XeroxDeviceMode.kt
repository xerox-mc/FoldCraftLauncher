package com.tungsten.fcl.xerox

import android.app.Activity
import android.content.Context
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import com.tungsten.fcl.R

/**
 * Explicit user-selected layout profile. No hardware-based auto detection is used.
 *
 * First launch forces the user to pick Mobile or Tablet, then press Continue.
 * The choice is stored in SharedPreferences ("launcher" / xerox_device_mode)
 * and can be changed later from Settings.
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

        // -1 = nothing selected yet
        var selected = when (current) {
            TABLET -> 1
            MOBILE -> 0
            else -> -1
        }

        val options = arrayOf(
            activity.getString(R.string.xerox_device_mode_mobile),
            activity.getString(R.string.xerox_device_mode_tablet)
        )

        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.xerox_device_mode_title)
            .setMessage(R.string.xerox_device_mode_message)
            .setSingleChoiceItems(options, selected) { d, which ->
                selected = which
                // Enable Continue as soon as the user picks an option
                (d as? AlertDialog)?.getButton(AlertDialog.BUTTON_POSITIVE)?.let { btn ->
                    btn.isEnabled = true
                    btn.alpha = 1.0f
                }
            }
            .setPositiveButton(R.string.xerox_device_mode_continue, null) // set listener later
            .create()

        dialog.setCancelable(!required)
        dialog.setCanceledOnTouchOutside(!required)

        // Use OnShowListener so the Positive button is guaranteed to exist
        dialog.setOnShowListener {
            val positiveBtn: Button? = dialog.getButton(AlertDialog.BUTTON_POSITIVE)

            // Start disabled if nothing is selected yet
            val initiallyEnabled = selected >= 0
            positiveBtn?.isEnabled = initiallyEnabled
            positiveBtn?.alpha = if (initiallyEnabled) 1.0f else 0.4f

            positiveBtn?.setOnClickListener {
                if (selected >= 0) {
                    val mode = if (selected == 1) TABLET else MOBILE
                    prefs.edit().putString(PREF_KEY, mode).apply()
                    dialog.dismiss()
                } else if (required) {
                    // Still required and nothing chosen → keep the dialog open
                    positiveBtn.isEnabled = false
                    positiveBtn.alpha = 0.4f
                }
            }
        }

        if (!activity.isFinishing && !activity.isDestroyed) {
            dialog.show()
        }
    }
}
