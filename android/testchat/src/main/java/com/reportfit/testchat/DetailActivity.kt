package com.reportfit.testchat

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * 시연용 판매 게시글·판매자 프로필 화면. 채팅방 위쪽 이름(프로필)이나 물건 줄(게시글)을 누르면 열린다.
 * 리포트핏 '다음에 할 일' 2단계([이 화면만 담기])를 시연하려고 만든 가짜 화면이며, 내용은 모두 지어낸 값이다.
 */
class DetailActivity : Activity() {
    private val dp get() = resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val profile = intent.getStringExtra(EXTRA_KIND) == KIND_PROFILE
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(16), px(20), px(24))
        }
        col.addView(TextView(this).apply {
            text = "‹  뒤로"
            textSize = 16f
            setTextColor(Color.DKGRAY)
            setPadding(0, px(4), 0, px(16))
            setOnClickListener { finish() }
        })
        if (profile) profile(col) else post(col)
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

    private fun post(col: LinearLayout) {
        // 사진 자리: 회색 상자 + 글자
        col.addView(TextView(this).apply {
            text = "아이패드 미니 6세대 사진"
            gravity = Gravity.CENTER
            textSize = 15f
            setTextColor(Color.GRAY)
            background = GradientDrawable().apply { cornerRadius = 12 * dp; setColor(Color.parseColor("#EEEEEE")) }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(240)))
        col.addView(seller())
        col.addView(divider())
        col.addView(text("아이패드 미니 6세대 64GB 와이파이", 20f, bold = true))
        col.addView(text("디지털기기 · 3일 전", 13f, color = Color.GRAY))
        col.addView(text("450,000원", 19f, bold = true, top = 10))
        col.addView(text(
            "사용감 거의 없고 박스 풀구성입니다.\n배터리 성능 93%, 케이스 끼워서 써서 흠집 없어요.\n\n" +
                "직거래는 어렵고 택배 거래만 합니다.\n안전결제는 수수료 때문에 안 돼요. 계좌이체만 가능합니다.\n" +
                "먼저 입금하시는 분께 드려요.",
            16f, top = 16,
        ))
        col.addView(text("채팅 3 · 관심 12 · 조회 241", 13f, color = Color.GRAY, top = 20))
    }

    private fun profile(col: LinearLayout) {
        col.addView(seller())
        col.addView(divider())
        col.addView(text("신뢰 점수 36.5점", 17f, bold = true))
        col.addView(text("가입일 2026년 11월 28일 · 인증 지역 1곳", 14f, color = Color.GRAY, top = 6))
        col.addView(text("판매 물품 4개", 17f, bold = true, top = 24))
        listOf(
            "아이패드 미니 6세대 64GB · 450,000원",
            "에어팟 프로 2세대 미개봉 · 180,000원",
            "닌텐도 스위치 OLED · 250,000원",
            "갤럭시 워치6 44mm · 150,000원",
        ).forEach { col.addView(text("· $it", 15f, top = 8)) }
        col.addView(text("받은 거래 후기 0개", 17f, bold = true, top = 24))
        col.addView(text("아직 받은 후기가 없어요.", 14f, color = Color.GRAY, top = 6))
    }

    private fun seller() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, px(16), 0, px(16))
        addView(TextView(context).apply {
            text = "판"
            gravity = Gravity.CENTER
            textSize = 18f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#FF7A3D")) }
        }, LinearLayout.LayoutParams(px(48), px(48)))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(12), 0, 0, 0)
            addView(text("판매왕123", 17f, bold = true))
            addView(text("대전 서구 둔산동", 13f, color = Color.GRAY))
        })
    }

    private fun divider() = TextView(this).apply { setBackgroundColor(Color.parseColor("#EEEEEE")); height = 1 }
        .also { it.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1)).apply { bottomMargin = px(16) } }

    private fun text(s: String, size: Float, bold: Boolean = false, color: Int = Color.BLACK, top: Int = 0) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setLineSpacing(0f, 1.2f)
        setPadding(0, px(top), 0, 0)
    }

    companion object {
        const val EXTRA_KIND = "kind"
        const val KIND_POST = "post"
        const val KIND_PROFILE = "profile"
    }
}
