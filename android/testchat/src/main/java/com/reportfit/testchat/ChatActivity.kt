package com.reportfit.testchat

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/**
 * 중고거래 채팅처럼 보이는 가짜 화면. 왼쪽 말풍선은 상대, 오른쪽은 나, 가운데는 날짜 구분선.
 * 목록은 ListView(재사용 목록)라 실제 앱처럼 화면 밖 메시지는 접근성 트리에 없다 → 스크롤 수집을 시험할 수 있다.
 * 등장 인물·계좌·전화번호는 모두 지어낸 값이다.
 */
class ChatActivity : Activity() {
    private val chat by lazy { Conversations.find(intent.getStringExtra(EXTRA_PARTNER)) }
    private val rows by lazy { chat.rows.toMutableList() }

    private lateinit var list: ListView
    private val adapter = object : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(position: Int) = rows[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getViewTypeCount() = 2
        override fun getItemViewType(position: Int) = if (rows[position] is DateRow) 0 else 1
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View = when (val r = rows[position]) {
            is DateRow -> dateView(r)
            is Msg -> msgView(r)
        }
    }

    private val dp get() = resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setOnApplyWindowInsetsListener { v, insets ->
                val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                v.setPadding(b.left, b.top, b.right, b.bottom)
                WindowInsets.CONSUMED
            }
        }
        // 상단: 상대 이름 + 거래 물건
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(10), px(16), px(10))
            setBackgroundColor(Color.parseColor("#FAFAFA"))
        }
        // 이름을 누르면 판매자 프로필, 물건 줄을 누르면 판매 게시글이 열린다 (시연용)
        header.addView(TextView(this).apply {
            text = chat.partner; textSize = 17f; setTypeface(typeface, Typeface.BOLD); setTextColor(Color.BLACK)
            setOnClickListener { if (chat.scam) open(DetailActivity.KIND_PROFILE) }
        })
        header.addView(TextView(this).apply {
            text = "${chat.item} · ${chat.price}  ›"; textSize = 13f; setTextColor(Color.DKGRAY)
            setOnClickListener { if (chat.scam) open(DetailActivity.KIND_POST) }
        })
        root.addView(header)

        list = ListView(this).apply {
            divider = null
            transcriptMode = ListView.TRANSCRIPT_MODE_ALWAYS_SCROLL
            isStackFromBottom = true
            adapter = this@ChatActivity.adapter
            setPadding(0, px(8), 0, px(8))
            clipToPadding = false
        }
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // 하단: 입력창 (보내기를 누르면 이 화면에만 추가된다)
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(px(8), px(6), px(8), px(6))
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#FAFAFA"))
        }
        val input = EditText(this).apply { hint = "메시지 보내기"; textSize = 15f }
        footer.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        footer.addView(Button(this).apply {
            text = "전송"
            setOnClickListener {
                val t = input.text.toString().trim()
                if (t.isNotEmpty()) { rows += Msg(true, t, "방금"); adapter.notifyDataSetChanged(); input.setText("") }
            }
        })
        root.addView(footer)
        setContentView(root)
    }

    private fun open(kind: String) = startActivity(Intent(this, DetailActivity::class.java).putExtra(DetailActivity.EXTRA_KIND, kind))

    private fun dateView(r: DateRow) = LinearLayout(this).apply {
        gravity = Gravity.CENTER
        setPadding(0, px(12), 0, px(12))
        addView(TextView(context).apply {
            text = r.label
            textSize = 12f
            setTextColor(Color.DKGRAY)
            setPadding(px(12), px(4), px(12), px(4))
            background = GradientDrawable().apply { cornerRadius = 50 * dp; setColor(Color.parseColor("#EEEEEE")) }
        })
    }

    private fun msgView(m: Msg) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        isBaselineAligned = false // 실제 채팅 앱처럼 시간은 말풍선 아래쪽에 붙인다
        gravity = (if (m.me) Gravity.END else Gravity.START) or Gravity.BOTTOM
        setPadding(px(12), px(4), px(12), px(4))
        val bubble = TextView(context).apply {
            text = m.text
            textSize = 15f
            maxWidth = (resources.displayMetrics.widthPixels * 0.68f).toInt()
            setTextColor(if (m.me) Color.WHITE else Color.BLACK)
            setPadding(px(12), px(8), px(12), px(8))
            background = GradientDrawable().apply {
                cornerRadius = 16 * dp
                setColor(if (m.me) Color.parseColor("#FF7A3D") else Color.parseColor("#F1F1F1"))
            }
        }
        val time = TextView(context).apply {
            text = m.time
            textSize = 11f
            setTextColor(Color.GRAY)
            setPadding(px(6), 0, px(6), 0)
        }
        if (m.me) { addView(time); addView(bubble) } else { addView(bubble); addView(time) }
    }

    companion object {
        const val EXTRA_PARTNER = "partner"
    }
}
