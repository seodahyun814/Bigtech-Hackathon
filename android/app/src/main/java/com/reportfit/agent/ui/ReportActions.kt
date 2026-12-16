package com.reportfit.agent.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.reportfit.agent.report.PoliceReportPdf
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 사건 자료 + 분석 + 상대방 조회 기록으로 경찰 제출용 PDF 한 부를 만든다 (폰 안에서만). */
fun makeReport(app: AppState): File {
    val m = app.store.current.value ?: error("모은 자료가 없어요")
    return PoliceReportPdf(m, app.draft, app.analysis, app.lookup, { app.store.file(m.caseId, it) }, ::itemTitle)
        .write(app.store.reportFile(m.caseId))
}

/** 문서를 새로 만들어(그사이 담은 캡처·조회 기록 반영) 앱 안 문서 보기 화면으로 바로 연다. 실패하면 안내 띠를 띄우고 false. */
suspend fun openReport(app: AppState): Boolean =
    runCatching { withContext(Dispatchers.IO) { makeReport(app) } }
        .onSuccess { app.reportFile = it; app.route = Route.REPORT }
        .onFailure { app.notice = AppNotice("문서를 만들지 못했어요: ${it.message}", BannerKind.ERROR) }
        .isSuccess

fun shareReport(context: Context, file: File) = shareFile(context, file, "application/pdf", "경찰 제출용 문서 저장 또는 공유")

/** 원본 캡처·대화 파일·해시 목록 ZIP 을 공유한다. */
suspend fun shareBundle(app: AppState, context: Context) {
    val id = app.store.current.value?.caseId ?: return
    runCatching { withContext(Dispatchers.IO) { app.store.exportBundle(id) } }
        .onSuccess { shareFile(context, it, "application/zip", "증거 원본 묶음 저장 또는 공유") }
        .onFailure { app.notice = AppNotice("증거 묶음을 만들지 못했어요.", BannerKind.ERROR) }
}

fun shareFile(context: Context, file: File, type: String, title: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType(type)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, if (type == "application/pdf") "사이버사기 피해 신고 자료" else "싹다정리 증거 묶음")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(file.name, uri)
    context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
