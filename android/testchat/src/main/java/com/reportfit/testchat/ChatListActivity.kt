package com.reportfit.testchat

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** 동네마켓 첫 화면: 채팅 목록. 줄을 누르면 그 상대와의 채팅방이 열린다. */
class ChatListActivity : Activity() {
    private val dp get() = resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(this).apply {
            text = "채팅"
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.BLACK)
            setPadding(px(20), px(18), px(20), px(14))
        })
        Conversations.all.forEach { col.addView(row(it)) }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.WHITE)
            addView(col)
            setOnApplyWindowInsetsListener { v, insets ->
                val b = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(b.left, b.top, b.right, b.bottom)
                WindowInsets.CONSUMED
            }
        }
        setContentView(scroll)
    }

    private fun row(c: Conversation) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(px(20), px(14), px(20), px(14))
        isClickable = true
        setOnClickListener { startActivity(Intent(this@ChatListActivity, ChatActivity::class.java).putExtra(ChatActivity.EXTRA_PARTNER, c.partner)) }
        addView(TextView(context).apply {
            text = c.partner.take(1)
            gravity = Gravity.CENTER
            textSize = 18f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor(if (c.scam) "#FF7A3D" else "#9AA5B1")) }
        }, LinearLayout.LayoutParams(px(48), px(48)))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(14), 0, px(8), 0)
            addView(TextView(context).apply {
                text = c.partner; textSize = 16f; setTypeface(typeface, Typeface.BOLD); setTextColor(Color.BLACK)
            })
            addView(TextView(context).apply {
                text = c.preview; textSize = 14f; setTextColor(Color.DKGRAY)
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(TextView(context).apply { text = c.when_; textSize = 12f; setTextColor(Color.GRAY) })
    }
}
