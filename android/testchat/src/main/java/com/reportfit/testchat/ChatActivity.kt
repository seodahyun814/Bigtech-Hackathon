package com.reportfit.testchat

import android.app.Activity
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
    private sealed interface Row
    private data class DateRow(val label: String) : Row
    private data class Msg(val me: Boolean, val text: String, val time: String) : Row

    private val rows = mutableListOf<Row>(
        DateRow("2026년 12월 4일 목요일"),
        Msg(false, "안녕하세요 아이패드 미니 6 구매 문의 주셨죠?", "오후 7:02"),
        Msg(true, "네 아직 판매 중인가요?", "오후 7:03"),
        Msg(false, "네 판매 중이에요. 사용감 거의 없고 박스 풀구성입니다", "오후 7:03"),
        Msg(true, "배터리 성능은 어느 정도인가요?", "오후 7:05"),
        Msg(false, "93%입니다. 케이스 끼워서 써서 흠집 없어요", "오후 7:06"),
        Msg(true, "직거래 가능할까요? 저는 수원이에요", "오후 7:08"),
        Msg(false, "제가 지방이라 직거래는 어렵고 택배로 보내드려요", "오후 7:09"),
        Msg(true, "그럼 안전결제로 할게요", "오후 7:10"),
        Msg(false, "안전결제는 수수료 때문에 안 돼요. 계좌로 보내주시면 바로 발송해요", "오후 7:11"),
        Msg(false, "다른 분도 연락 와서 오늘 입금하시는 분께 드리려고요", "오후 7:11"),
        Msg(true, "음 조금 불안한데요", "오후 7:13"),
        Msg(false, "걱정되시면 제 신분증 사진 보내드릴게요. 거래 많이 해봤어요", "오후 7:14"),
        Msg(true, "알겠습니다. 가격은 45만원 맞죠?", "오후 7:16"),
        Msg(false, "네 45만원이요. 국민 123456-01-234567 예금주 김판매 입니다", "오후 7:17"),
        Msg(false, "연락처는 010-1234-5678 이에요", "오후 7:17"),
        Msg(true, "45만원 입금했습니다", "오후 7:25"),
        Msg(true, "입금자명 이구매 입니다", "오후 7:25"),
        Msg(false, "확인했습니다. 내일 오전에 편의점 택배로 보낼게요", "오후 7:31"),
        Msg(true, "송장번호 꼭 보내주세요", "오후 7:32"),
        Msg(false, "네네", "오후 7:32"),
        DateRow("2026년 12월 5일 금요일"),
        Msg(true, "안녕하세요 발송하셨나요?", "오후 1:10"),
        Msg(true, "송장번호 부탁드려요", "오후 3:42"),
        Msg(false, "오늘 바빠서 내일 보내드릴게요", "오후 6:20"),
        Msg(true, "어제 오전에 보내주신다고 하셨잖아요", "오후 6:21"),
        Msg(true, "그럼 내일은 꼭 보내주세요", "오후 6:22"),
        DateRow("2026년 12월 6일 토요일"),
        Msg(true, "오늘 발송하시는 거 맞죠?", "오전 10:05"),
        Msg(true, "전화도 안 받으시네요", "오후 2:30"),
        Msg(true, "답장 없으시면 환불해 주세요", "오후 5:12"),
        Msg(true, "계속 연락이 안 되면 신고하겠습니다", "오후 9:40"),
    )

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
        header.addView(TextView(this).apply { text = "판매왕123"; textSize = 17f; setTypeface(typeface, Typeface.BOLD); setTextColor(Color.BLACK) })
        header.addView(TextView(this).apply { text = "아이패드 미니 6세대 64GB · 450,000원"; textSize = 13f; setTextColor(Color.DKGRAY) })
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
}
