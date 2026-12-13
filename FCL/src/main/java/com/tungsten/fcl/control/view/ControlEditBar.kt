package com.tungsten.fcl.control.view

import android.content.Context
import android.util.TypedValue
import android.view.LayoutInflater
import android.widget.LinearLayout
import com.tungsten.fcl.R
import com.tungsten.fcllibrary.component.view.FCLButton

/**
 * 编辑模式悬浮操作栏：跟随选中控件显示，提供设置、复制、删除操作
 */
class ControlEditBar(context: Context) : LinearLayout(context) {

    /** 操作回调，由 ViewManager 实现并转发到编辑逻辑 */
    interface Listener {
        fun onSettings()
        fun onCopy()
        fun onDelete()

        /** 跨组操作：把选中控件复制/移动到其他控件组 */
        fun onCrossGroup()
    }

    private var listener: Listener? = null
    private val actionButtons = ArrayList<FCLButton>()

    /**
     * The selected profile changes control density only; actual positioning is always
     * clamped to the live game window, so both profiles remain safe on resized windows.
     */
    fun applyDeviceProfile(tablet: Boolean) {
        val density = resources.displayMetrics.density
        val horizontal = if (tablet) (12 * density).toInt() else (7 * density).toInt()
        val vertical = if (tablet) (8 * density).toInt() else (5 * density).toInt()
        val textSp = if (tablet) 14f else 11f
        actionButtons.forEach { button ->
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
            button.setPadding(horizontal, vertical, horizontal, vertical)
            button.minimumHeight = (if (tablet) 40f else 34f).let { (it * density).toInt() }
        }
        requestLayout()
    }

    fun setListener(listener: Listener) {
        this.listener = listener
    }

    /** 淡入显示（由 ViewManager 定位后调用） */
    fun showAnimated() {
        animate().cancel()
        visibility = VISIBLE
        animate().alpha(1f).setDuration(ANIMATION_DURATION).start()
    }

    /** 淡出隐藏 */
    fun hideAnimated() {
        if (visibility != VISIBLE) {
            return
        }
        animate().cancel()
        animate().alpha(0f).setDuration(ANIMATION_DURATION).withEndAction {
            visibility = GONE
        }.start()
    }

    init {
        orientation = HORIZONTAL
        // 按钮经 XML 构造（app:ripple="true"）：代码构造的 FCLButton ripple 恒为 false，
        // 触摸抬起与主题刷新都会把背景覆盖回透明
        listOf(
            R.string.menu_settings to Runnable { listener?.onSettings() },
            R.string.edit_view_clone to Runnable { listener?.onCopy() },
            R.string.edit_bar_cross_group to Runnable { listener?.onCrossGroup() },
            R.string.edit_view_delete to Runnable { listener?.onDelete() }
        ).forEach { (textRes, action) ->
            val button = LayoutInflater.from(context)
                .inflate(R.layout.item_control_edit_bar_button, this, false) as FCLButton
            button.text = context.getString(textRes)
            button.setOnClickListener { action.run() }
            actionButtons.add(button)
            addView(button)
        }
    }

    companion object {
        private const val ANIMATION_DURATION = 150L
    }
}
