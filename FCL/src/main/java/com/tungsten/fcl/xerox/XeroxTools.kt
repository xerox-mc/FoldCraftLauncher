package com.tungsten.fcl.xerox

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.view.*
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.tungsten.fcl.control.FCLInput
import com.tungsten.fcl.control.view.ControlButton
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fclauncher.utils.FCLPath
import com.tungsten.fcllibrary.component.theme.ThemeEngine
import org.json.JSONObject
import java.io.File
import kotlin.math.*

/** Launcher settings only: nothing on the device or processor is changed. */
object Performance {
    // name to tier: 0 = entry, 1 = mid, 2 = high
    private val chips = linkedMapOf(
        "MediaTek Helio" to listOf("A22 / A25 / P22 / P35" to 0, "G25 / G35 / G36 / G37" to 0, "G70 / G80 / G81 / G85 / G88" to 1, "G90 / G91 / G95 / G96 / G99 / G100" to 1),
        "MediaTek Dimensity" to listOf("700 / 720 / 6020 / 6080 / 6100 / 6300" to 1, "800 / 900 / 1000 / 7000" to 1, "1100 / 1200 / 1300 / 8000 / 8100" to 2, "8200 / 8300 / 8400 / 9000+" to 2),
        "Snapdragon" to listOf("4xx / 4 Gen" to 0, "6xx / 6 Gen" to 1, "7xx / 7 Gen" to 1, "845 / 855 / 865 / 870" to 2, "888 / 8 Gen / 8 Elite" to 2),
        "Samsung Exynos" to listOf("850 / 7884 / 7904" to 0, "9610 / 9611 / 1280 / 1330" to 1, "1380 / 1480 / 1580" to 1, "990 / 2100 / 2200 / 2400 / 2500" to 2),
        "Unisoc" to listOf("SC9863A / T310 / T606" to 0, "T610 / T616 / T618 / T620" to 0, "T750 / T760 / T820" to 1)
    )

    @JvmStatic
    fun show(context: Context) {
        val brands = chips.keys.toTypedArray()
        AlertDialog.Builder(context).setTitle("نوع المعالج").setItems(brands) { _, b ->
            val list = chips.getValue(brands[b])
            AlertDialog.Builder(context).setTitle(brands[b])
                .setItems(list.map { it.first }.toTypedArray()) { _, c -> askRam(context, list[c].second) }
                .show()
        }.show()
    }

    private fun askRam(context: Context, tier: Int) {
        val sizes = intArrayOf(2, 4, 6, 8, 12, 16)
        val info = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        val real = (info.totalMem / 1048576).toInt()
        val free = StatFs(Environment.getExternalStorageDirectory().path).availableBytes / (1L shl 30)
        AlertDialog.Builder(context)
            .setTitle("الرام (فاضي ${free}GB)")
            .setItems(sizes.map { "$it GB" }.toTypedArray()) { _, i ->
                // never give the game more than 45% of the real RAM
                val memory = min(intArrayOf(768, 1536, 2560, 3072, 4096, 6144)[i], real * 45 / 100)
                Profiles.getSelectedProfile().globalVersionSetting.apply {
                    isAutoMemory = false
                    maxMemory = memory
                }
                val file = File(FCLPath.FILES_DIR, "menu_setting.json")
                val json = runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())
                json.put("windowScale", if (sizes[i] <= 2) 0.5 else doubleArrayOf(0.6, 0.8, 1.0)[tier])
                runCatching { file.writeText(json.toString()) }
                Toast.makeText(context, "اتظبط: ${memory}MB", Toast.LENGTH_LONG).show()
            }.show()
    }
}

class ColorWheel(context: Context, private val pick: (Int) -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onMeasure(w: Int, h: Int) {
        val size = (260 * resources.displayMetrics.density).toInt()
        setMeasuredDimension(size, size)
    }
    override fun onDraw(canvas: Canvas) {
        val c = width / 2f
        val r = min(width, height) / 2f
        paint.shader = SweepGradient(c, c, IntArray(7) { Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f)) }, null)
        canvas.drawCircle(c, c, r, paint)
        paint.shader = RadialGradient(c, c, r, Color.WHITE, 0x00FFFFFF, Shader.TileMode.CLAMP)
        canvas.drawCircle(c, c, r, paint)
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val dx = e.x - width / 2f
        val dy = e.y - height / 2f
        val hue = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 360) % 360).toFloat()
        val sat = min(1f, hypot(dx, dy) / (min(width, height) / 2f))
        if (e.actionMasked == MotionEvent.ACTION_UP) pick(Color.HSVToColor(floatArrayOf(hue, sat, 1f)))
        return true
    }
    companion object {
        @JvmStatic
        fun show(context: Context) {
            val wheel = ColorWheel(context) {
                ThemeEngine.getInstance().applyAndSave(context, it)
                ThemeEngine.getInstance().applyAndSaveDark(context, it)
            }
            AlertDialog.Builder(context).setView(FrameLayout(context).apply {
                addView(wheel, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            }).setPositiveButton("تمام", null).show()
        }
    }
}

object AutoClicker {
    private var dot: View? = null
    private var running = false

    private fun addDot(activity: Activity): View {
        dot?.takeIf { it.isAttachedToWindow }?.let { return it }
        running = false
        val size = (44 * activity.resources.displayMetrics.density).toInt()
        val view = View(activity)
        view.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x66FF0000)
            setStroke(4, Color.WHITE)
        }
        view.elevation = 1000f
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        root.addView(view, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
        var dx = 0f
        var dy = 0f
        view.setOnTouchListener { v, e ->
            if (running) return@setOnTouchListener false
            if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                dx = v.x - e.rawX
                dy = v.y - e.rawY
            } else if (e.actionMasked == MotionEvent.ACTION_MOVE) {
                v.x = e.rawX + dx
                v.y = e.rawY + dy
            }
            true
        }
        dot = view
        return view
    }

    @JvmStatic
    fun place(activity: Activity) {
        running = false
        addDot(activity)
        Toast.makeText(activity, "حرّك الدايرة فوق الزرار", Toast.LENGTH_SHORT).show()
    }

    private fun buttonAt(view: View, x: Int, y: Int): ControlButton? {
        if (!view.isShown) return null
        if (view is ViewGroup) {
            for (i in view.childCount - 1 downTo 0) buttonAt(view.getChildAt(i), x, y)?.let { return it }
        }
        val rect = Rect()
        return if (view is ControlButton && view.getGlobalVisibleRect(rect) && rect.contains(x, y)) view else null
    }

    private fun send(view: View, down: Long, action: Int) {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, view.width / 2f, view.height / 2f, 0)
        view.dispatchTouchEvent(event)
        event.recycle()
    }

    /** Start/stop: clicks the control under the dot, or left mouse if there is none. */
    @JvmStatic
    fun toggle(activity: Activity, input: FCLInput) {
        val view = dot
        if (view == null || !view.isAttachedToWindow) return place(activity)
        running = !running
        view.alpha = if (running) 0.35f else 1f
        if (!running) return
        val click = object : Runnable {
            override fun run() {
                if (!running || !view.isAttachedToWindow) return
                val at = IntArray(2)
                view.getLocationOnScreen(at)
                val button = buttonAt(activity.window.decorView, at[0] + view.width / 2, at[1] + view.height / 2)
                val down = SystemClock.uptimeMillis()
                if (button != null) send(button, down, MotionEvent.ACTION_DOWN)
                else input.sendKeyEvent(FCLInput.MOUSE_LEFT, true)
                view.postDelayed({
                    if (button != null) send(button, down, MotionEvent.ACTION_UP)
                    else input.sendKeyEvent(FCLInput.MOUSE_LEFT, false)
                }, 40)
                view.postDelayed(this, 100)
            }
        }
        view.post(click)
    }
}
