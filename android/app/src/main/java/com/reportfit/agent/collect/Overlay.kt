package com.reportfit.agent.collect

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.reportfit.agent.R

/**
 * 지원 앱 위에 뜨는 작은 버튼 묶음. 접근성 오버레이 창이라 별도 '다른 앱 위에 그리기' 권한이 필요 없다.
 * 색·크기는 res/values/overlay.xml 에서 디자이너가 바꾼다.
 */
class Overlay(private val context: Context, private val actions: Actions) {
    interface Actions {
        fun collectFromHere()
        fun collectThisScreen()
        fun stop()
        fun openApp()
        fun dismiss()
    }

    private val wm = context.getSystemService(WindowManager::class.java)
    private val res = context.resources
    private val dp = res.displayMetrics.density
    private var root: LinearLayout? = null
    private lateinit var title: TextView
    private lateinit var status: TextView
    private lateinit var from: Button
    private lateinit var single: Button
    private lateinit var stopBtn: Button
    private lateinit var open: Button
    private lateinit var close: Button

    val isShowing get() = root != null

    /** [hasChat] 이 false 면(KREAM) 대화 대신 거래 내역 화면을 담으라고 안내한다 */
    fun show(appLabel: String, state: Collection.State, hasChat: Boolean = true) {
        if (root == null) attach()
        title.text = context.getString(R.string.overlay_title, appLabel)
        val running = state is Collection.State.Running
        val done = state is Collection.State.Done || state is Collection.State.Failed
        status.text = when (state) {
            Collection.State.Idle -> context.getString(if (hasChat) R.string.overlay_hint else R.string.overlay_hint_history)
            is Collection.State.Running -> state.step?.let { context.getString(R.string.overlay_agent_step, it) }
                ?: context.getString(R.string.overlay_running, state.pages, state.messages)
            is Collection.State.Done -> context.getString(R.string.overlay_done, state.reason, state.pages, state.messages)
            is Collection.State.Failed -> state.message
        }
        from.visibility = if (running) View.GONE else View.VISIBLE
        single.visibility = if (running) View.GONE else View.VISIBLE
        stopBtn.visibility = if (running) View.VISIBLE else View.GONE
        open.visibility = if (done) View.VISIBLE else View.GONE
        close.visibility = if (running) View.GONE else View.VISIBLE
    }

    fun hide() {
        root?.let { runCatching { wm.removeView(it) } }
        root = null
    }

    /** 화면을 찍는 순간에는 오버레이가 찍히지 않도록 잠깐 숨긴다. */
    fun setHiddenForCapture(hidden: Boolean) {
        root?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
    }

    private fun attach() {
        val pad = (12 * dp).toInt()
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = 16 * dp
                setColor(context.getColor(R.color.overlay_bg))
            }
            elevation = 8 * dp
        }
        title = text(15f, bold = true)
        status = text(13f).apply { maxWidth = (240 * dp).toInt() }
        from = button(R.string.overlay_collect_from_here, primary = true) { actions.collectFromHere() }
        single = button(R.string.overlay_collect_this_screen) { actions.collectThisScreen() }
        stopBtn = button(R.string.overlay_stop, primary = true) { actions.stop() }
        open = button(R.string.overlay_open_app, primary = true) { actions.openApp() }
        close = button(R.string.overlay_close) { actions.dismiss() }
        listOf(title, status, from, single, stopBtn, open, close).forEach(box::addView)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = (8 * dp).toInt()
        }
        wm.addView(box, lp)
        root = box
    }

    private fun text(sizeSp: Float, bold: Boolean = false) = TextView(context).apply {
        textSize = sizeSp
        setTextColor(context.getColor(R.color.overlay_text))
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, 0, 0, (6 * dp).toInt())
    }

    private fun button(label: Int, primary: Boolean = false, onClick: () -> Unit) = Button(context).apply {
        setText(label)
        isAllCaps = false
        textSize = 14f
        setTextColor(context.getColor(if (primary) R.color.overlay_primary_text else R.color.overlay_text))
        background = GradientDrawable().apply {
            cornerRadius = 10 * dp
            setColor(context.getColor(if (primary) R.color.overlay_primary else R.color.overlay_secondary))
        }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = (6 * dp).toInt() }
        setOnClickListener { onClick() }
    }
}
