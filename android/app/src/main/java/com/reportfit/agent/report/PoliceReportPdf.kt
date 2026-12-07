package com.reportfit.agent.report

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.reportfit.agent.store.EvidenceItem
import com.reportfit.agent.store.EvidenceManifest
import com.reportfit.agent.ui.DraftForm
import com.reportfit.agent.ui.LookupRecord
import java.io.File
import java.time.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 경찰 제출용 문서 한 부(PDF)를 폰에서 만든다. 서버로 다시 보내지 않는다.
 * 사건 개요 · 진술서 초안 · 의심 정황 · 상대방 조회 결과 · 증거 목록(SHA-256) · 대화 기록 · 캡처 화면 · 다음 할 일을 한 파일에 담는다.
 * 경찰에 내는 문서이므로 상대방 계좌·연락처를 가리지 않는다(화면 미리보기만 가린다).
 */
class PoliceReportPdf(
    private val manifest: EvidenceManifest,
    private val draft: DraftForm,
    private val analysis: JsonObject?,
    private val lookup: LookupRecord?,
    private val fileOf: (String) -> File,
    private val itemTitle: (EvidenceItem) -> String,
) {
    fun write(out: File): File {
        val w = Writer(manifest.caseId)
        try {
            cover(w)
            overview(w)
            statement(w)
            suspicious(w)
            lookupSection(w)
            evidenceList(w)
            chats(w)
            images(w)
            missing(w)
            nextSteps(w)
            out.parentFile?.mkdirs()
            out.outputStream().use { w.finish(it) }
        } finally {
            w.close()
        }
        return out
    }

    // ---------- 섹션 ----------

    private fun cover(w: Writer) {
        w.text("사이버사기 피해 신고 자료", 22f, bold = true, color = NAVY, after = 6f)
        w.text("작성일 ${LocalDate.now()}  ·  자료 번호 ${manifest.caseId}", 10f, color = GRAY, after = 4f)
        w.text(
            "피해자가 직접 모은 자료를 리포트핏(AI 도우미)이 정리한 문서입니다. 사실과 다른 내용은 고쳐서 제출하세요. " +
                "AI 분석은 참고용이며 사기 여부를 확정하지 않습니다.",
            9.5f, color = GRAY, after = 14f,
        )
        w.rule()
    }

    private fun overview(w: Writer) {
        val ex = analysis?.obj("extracted_information")
        w.heading("1. 사건 개요")
        val rows = listOf(
            "피해 유형" to (FRAUD_LABELS[draft.fraudType] ?: draft.fraudType),
            "거래(송금) 일자" to draft.incidentDate.ifBlank { ex?.str("transaction_date").orEmpty() },
            "피해 금액" to (draft.amountValue ?: ex?.str("amount")?.toLongOrNull())?.let { "%,d원".format(it) }.orEmpty(),
            "거래한 곳" to draft.platform.ifBlank { ex?.str("platform").orEmpty() },
            "송금 방식" to ex?.str("transaction_method").orEmpty(),
            "상대방 이름·닉네임" to ex?.str("counterparty_name").orEmpty(),
            "상대방 계좌" to ex?.str("account_number").orEmpty(),
            "상대방 연락처" to ex?.str("contact").orEmpty(),
            "상대방 정보(입력)" to draft.counterparty,
        )
        rows.forEach { (k, v) -> w.field(k, v.ifBlank { "확인 안 됨" }) }
        w.gap(8f)
    }

    private fun statement(w: Writer) {
        w.heading("2. 피해 내용 (진술서 초안)")
        val st = analysis?.str("statement_draft").orEmpty().ifBlank { draft.description }
        w.text(st.ifBlank { "작성된 내용이 없습니다." }, 10.5f, after = 10f)
    }

    private fun suspicious(w: Writer) {
        val summary = analysis?.str("summary").orEmpty()
        val factors = analysis?.arr("suspicious_factors").objs()
        if (summary.isBlank() && factors.isEmpty()) return
        w.heading("3. 사기로 의심되는 정황")
        if (summary.isNotBlank()) w.text(summary, 10.5f, after = 6f)
        factors.forEachIndexed { i, f ->
            w.text("${i + 1}) ${f.str("title")}", 10.5f, bold = true, after = 2f)
            w.text(f.str("explanation"), 10f, color = DARK, indent = 14f, after = 5f)
        }
        w.gap(6f)
    }

    private fun lookupSection(w: Writer) {
        w.heading("4. 상대방 사기 피해 이력 조회")
        val l = lookup
        if (l == null) {
            w.text("조회하지 않았습니다. 경찰청 '사이버사기 피해 신고 이력 조회'와 더치트(thecheat.co.kr)에서 확인할 수 있습니다.", 10f, color = DARK, after = 8f)
            return
        }
        if (l.phone.isNotBlank()) w.field("조회한 전화번호", l.phone)
        if (l.account.isNotBlank()) w.field("조회한 계좌번호", l.account)
        w.field("경찰청 신고 이력", l.police.label)
        w.field("더치트 피해 사례", l.thecheat.label)
        w.text("조회일 ${l.checkedOn} · 피해자가 경찰청·더치트 조회 화면에서 직접 확인한 결과입니다. 이력이 없어도 안전하다는 뜻은 아닙니다.", 9f, color = GRAY, after = 8f)
    }

    private fun evidenceList(w: Writer) {
        val items = manifest.items.filterNot { it.excluded }
        w.heading("5. 증거 목록")
        w.text("파일 원본과 해시(SHA-256)는 함께 내는 증거 묶음(zip)의 hashes.txt 와 같습니다. 해시가 같으면 수집 뒤 파일이 바뀌지 않았다는 뜻입니다.", 9f, color = GRAY, after = 6f)
        if (items.isEmpty()) w.text("모은 자료가 없습니다.", 10f, after = 8f)
        items.forEachIndexed { i, it ->
            w.text("증거 ${i + 1}. ${itemTitle(it)}", 10.5f, bold = true, after = 2f)
            val meta = listOfNotNull(it.sourceLabel ?: it.sourceApp, it.capturedAt?.let { t -> "수집 $t" }).joinToString(" · ")
            if (meta.isNotBlank()) w.text(meta, 9f, color = GRAY, indent = 14f, after = 2f)
            it.images.forEach { img ->
                w.text("${img.file}  ${if (img.captureBlocked) "(앱 화면 보호로 캡처 안 됨 · 글자만 수집)" else "SHA-256 ${img.sha256.orEmpty()}"}", 8f, color = GRAY, indent = 14f, after = 1f)
            }
            it.file?.let { f -> w.text("$f  SHA-256 ${it.sha256.orEmpty()}", 8f, color = GRAY, indent = 14f, after = 1f) }
            w.gap(4f)
        }
        w.gap(4f)
    }

    private fun chats(w: Writer) {
        val items = manifest.items.filterNot { it.excluded }
        val withChat = items.filter { (it.chat?.messages?.isNotEmpty() == true) || it.kind == EvidenceItem.KAKAO_EXPORT }
        if (withChat.isEmpty()) return
        w.heading("6. 대화 기록")
        withChat.forEach { it ->
            val n = items.indexOf(it) + 1
            w.text("증거 $n. ${itemTitle(it)}" + (it.chat?.counterpart?.let { c -> " · 상대방 $c" } ?: ""), 10.5f, bold = true, after = 4f)
            val msgs = it.chat?.messages.orEmpty()
            if (msgs.isNotEmpty()) {
                var lastDate: String? = null
                msgs.forEach { m ->
                    if (m.dateLabel != null && m.dateLabel != lastDate) { lastDate = m.dateLabel; w.text("— ${m.dateLabel} —", 8.5f, color = GRAY, after = 2f) }
                    val who = when (m.side) { "me" -> "나"; "other" -> it.chat?.counterpart ?: "상대방"; else -> "?" }
                    w.text("$who${m.timeLabel?.let { t -> " ($t)" }.orEmpty()}: ${m.text}", 9.5f, color = if (m.side == "me") DARK else NAVY, indent = 8f, after = 2f)
                }
            } else it.file?.let { f ->
                val lines = runCatching { fileOf(f).readLines() }.getOrDefault(emptyList())
                lines.take(MAX_TXT_LINES).filter { l -> l.isNotBlank() }.forEach { l -> w.text(l, 9f, color = DARK, indent = 8f, after = 1f) }
                if (lines.size > MAX_TXT_LINES) w.text("… (이하 ${lines.size - MAX_TXT_LINES}줄은 증거 묶음의 원본 파일 $f 참고)", 8.5f, color = GRAY, indent = 8f, after = 2f)
            }
            w.gap(8f)
        }
    }

    private fun images(w: Writer) {
        val items = manifest.items.filterNot { it.excluded }
        val shots = items.flatMap { it -> it.images.filterNot { img -> img.captureBlocked }.map { img -> it to img } }
        if (shots.isEmpty()) return
        w.heading("7. 캡처 화면")
        shots.forEachIndexed { i, (item, img) ->
            val bmp = decode(fileOf(img.file)) ?: return@forEachIndexed
            try {
                w.image(bmp, "그림 ${i + 1}. 증거 ${items.indexOf(item) + 1} ${kindShort(item)} · ${img.file}")
            } finally {
                bmp.recycle()
            }
        }
        w.gap(6f)
    }

    private fun missing(w: Writer) {
        val miss = analysis?.arr("missing_information").strs()
        val check = analysis?.arr("evidence_checklist").strs()
        if (miss.isEmpty() && check.isEmpty()) return
        w.heading("8. 더 챙기면 좋은 자료")
        miss.forEach { w.text("• 확인 필요: $it", 10f, after = 2f) }
        check.forEach { w.text("• $it", 10f, after = 2f) }
        w.gap(8f)
    }

    private fun nextSteps(w: Writer) {
        w.heading("9. 다음에 할 일")
        val actions = analysis?.obj("action_plan")?.arr("next_actions").objs()
        if (actions.isEmpty()) {
            DEFAULT_STEPS.forEachIndexed { i, (t, d) ->
                w.text("${i + 1}. $t", 10.5f, bold = true, after = 2f)
                w.text(d, 10f, color = DARK, indent = 14f, after = 5f)
            }
        } else actions.forEachIndexed { i, a ->
            w.text("${i + 1}. [${a.str("when")}] ${a.str("title")}", 10.5f, bold = true, after = 2f)
            w.text(a.str("detail"), 10f, color = DARK, indent = 14f, after = 1f)
            val where = listOf(a.str("where"), a.str("source_url")).filter { it.isNotBlank() }.joinToString(" · ")
            if (where.isNotBlank()) w.text(where, 9f, color = GRAY, indent = 14f, after = 5f)
        }
    }

    private fun kindShort(item: EvidenceItem) = itemTitle(item).substringBefore(" (")

    private fun decode(f: File): Bitmap? {
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1400) sample *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    // ---------- 쪽 나눔을 맡는 작은 글쓰기 도구 ----------

    private class Writer(private val caseId: String) {
        private val doc = PdfDocument()
        private var page: PdfDocument.Page? = null
        private var no = 0
        var y = 0f
        private val canvas: Canvas get() = page!!.canvas
        private val width = PAGE_W - MARGIN * 2

        init { newPage() }

        fun newPage() {
            page?.let { footer(it.canvas); doc.finishPage(it) }
            no++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W.toInt(), PAGE_H.toInt(), no).create())
            y = MARGIN
            if (no > 1) {
                paint(8f, GRAY).let { p -> canvas.drawText("사이버사기 피해 신고 자료 · $caseId", MARGIN, MARGIN - 18f, p) }
            }
        }

        private fun footer(c: Canvas) {
            val p = paint(8f, GRAY)
            c.drawText("$no 쪽", PAGE_W - MARGIN - p.measureText("$no 쪽"), PAGE_H - 24f, p)
            c.drawText("리포트핏으로 정리 · AI 정리 내용은 참고용", MARGIN, PAGE_H - 24f, p)
        }

        private fun ensure(h: Float) { if (y + h > PAGE_H - MARGIN) newPage() }

        fun gap(h: Float) { y += h }

        fun heading(t: String) {
            ensure(60f) // 제목만 쪽 끝에 남지 않게
            text(t, 14f, bold = true, color = TEAL, after = 6f)
        }

        fun rule() {
            ensure(10f)
            canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, Paint().apply { color = LINE; strokeWidth = 0.8f })
            y += 12f
        }

        fun field(label: String, value: String) {
            val lw = 110f
            val l = layout(value, 10.5f, false, NAVY, width - lw)
            ensure(l.height.toFloat().coerceAtMost(40f))
            canvas.drawText(label, MARGIN, y + 11f, paint(10f, GRAY))
            draw(l, MARGIN + lw)
            y += 4f
        }

        fun text(t: String, size: Float, bold: Boolean = false, color: Int = NAVY, indent: Float = 0f, after: Float = 0f) {
            if (t.isBlank()) return
            draw(layout(t, size, bold, color, width - indent), MARGIN + indent)
            y += after
        }

        /** 줄 단위로 그려서 긴 글이 쪽을 넘어가도 잘리지 않게 한다. */
        private fun draw(l: StaticLayout, x: Float) {
            for (i in 0 until l.lineCount) {
                val top = l.getLineTop(i).toFloat(); val bottom = l.getLineBottom(i).toFloat()
                ensure(bottom - top)
                canvas.save()
                canvas.translate(x, y - top)
                canvas.clipRect(0f, top, l.width.toFloat(), bottom)
                l.draw(canvas)
                canvas.restore()
                y += bottom - top
            }
        }

        fun image(b: Bitmap, caption: String) {
            val maxW = width * 0.62f
            val maxH = PAGE_H - MARGIN * 2 - 40f
            val scale = minOf(maxW / b.width, maxH / b.height)
            val w = b.width * scale; val h = b.height * scale
            ensure(h + 26f)
            val left = MARGIN + (width - w) / 2
            val dst = RectF(left, y, left + w, y + h)
            canvas.drawBitmap(b, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.drawRect(dst, Paint().apply { style = Paint.Style.STROKE; color = LINE; strokeWidth = 0.8f })
            y += h + 4f
            text(caption, 8.5f, color = GRAY, after = 12f)
        }

        fun finish(out: java.io.OutputStream) {
            page?.let { footer(it.canvas); doc.finishPage(it) }
            page = null
            doc.writeTo(out)
        }

        fun close() = doc.close()

        private fun paint(size: Float, color: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }

        private fun layout(t: String, size: Float, bold: Boolean, color: Int, w: Float): StaticLayout =
            StaticLayout.Builder.obtain(t, 0, t.length, paint(size, color, bold), w.toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.25f)
                .build()
    }

    companion object {
        private const val PAGE_W = 595f // A4, 1pt = 1/72in
        private const val PAGE_H = 842f
        private const val MARGIN = 48f
        private const val MAX_TXT_LINES = 400
        private val FRAUD_LABELS = mapOf(
            "used_goods" to "중고거래 사기", "jeonse" to "전세사기", "employment" to "취업사기",
            "investment" to "투자사기", "romance" to "로맨스스캠", "loan" to "대출사기",
        )
        private val NAVY = Color.rgb(0x13, 0x22, 0x3B)
        private val DARK = Color.rgb(0x3A, 0x47, 0x5C)
        private val GRAY = Color.rgb(0x6B, 0x77, 0x8A)
        private val TEAL = Color.rgb(0x0E, 0x7C, 0x76)
        private val RED = Color.rgb(0xC6, 0x28, 0x28)
        private val LINE = Color.rgb(0xDD, 0xE3, 0xEA)

        val DEFAULT_STEPS = listOf(
            "경찰에 신고하기" to "경찰청 사이버범죄 신고시스템(ecrm.police.go.kr)에서 온라인으로 신고하거나 가까운 경찰서에 이 문서와 증거 묶음을 가져가세요. 긴급하면 112.",
            "송금한 은행에 지급정지 요청" to "계좌로 돈을 보냈다면 바로 송금한 은행 고객센터에 연락해 사기 피해를 알리고 지급정지를 요청하세요.",
            "거래한 곳에 신고" to "당근 등 거래 플랫폼의 신고 기능으로 상대방 계정을 신고하고, 대화방은 지우지 말고 남겨 두세요.",
        )

        private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        private fun JsonObject.obj(k: String) = this[k] as? JsonObject
        private fun JsonObject.arr(k: String) = this[k] as? JsonArray
        private fun JsonArray?.objs() = this.orEmpty().mapNotNull { it as? JsonObject }
        private fun JsonArray?.strs() = this.orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.filter { it.isNotBlank() }
    }
}
