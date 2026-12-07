package com.reportfit.agent.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import com.reportfit.agent.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.reportfit.agent.BuildConfig
import com.reportfit.agent.report.PoliceReportPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.json.JSONObject

/**
 * 분석 결과는 웹의 결과 화면(/result)을 그대로 보여 준다. 웹과 같은 화면·기능(진술서·체크리스트·PDF)을 한 곳에서 관리하기 위해서다.
 * 웹 결과 화면은 sessionStorage 'fraud_case' 를 읽으므로, 같은 주소의 가벼운 페이지(/health)를 먼저 열어 값을 넣고 /result 로 넘어간다.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ResultScreen(app: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var webView by remember { mutableStateOf<WebView?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val base = BuildConfig.API_BASE_URL.trimEnd('/')
    val caseJson = remember(app.analysis) { fraudCaseJson(app) }

    BackHandler {
        val w = webView
        if (w != null && w.canGoBack() && w.url?.endsWith("/result") != true) w.goBack() else app.route = Route.DRAFT
    }

    var exporting by remember { mutableStateOf(false) }
    var nextSteps by remember { mutableStateOf(false) }
    fun exportReport() = scope.launch {
        if (exporting) return@launch
        exporting = true
        runCatching { withContext(Dispatchers.IO) { makeReport(app) } }
            .onSuccess { nextSteps = true; shareFile(context, it, "application/pdf", "경찰 제출용 문서 저장·공유") }
            .onFailure { app.notice = AppNotice("문서를 만들지 못했어요: ${it.message}", BannerKind.ERROR) }
        exporting = false
    }
    Column(Modifier.fillMaxSize().background(Brand.Bg).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(end = Space.xl), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { app.route = Route.DRAFT }, modifier = Modifier.padding(start = Space.xs)) {
                Icon(painterResource(R.drawable.ic_back), contentDescription = "뒤로", tint = Brand.Navy)
            }
            StepBar(4, Modifier.weight(1f))
        }
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    var injected = false
                    webViewClient = object : WebViewClient() {
                        // 앱 안에서는 위쪽 막대·단계 표시를 앱이 그리므로 웹의 머리말·단계·탭 닫기 안내를 숨긴다 (웹 화면 자체는 그대로).
                        private fun embed(view: WebView, url: String) {
                            if (url.startsWith(base) && url.contains("/result")) view.evaluateJavascript(EMBED_CSS_JS, null)
                        }
                        override fun onPageCommitVisible(view: WebView, url: String) = embed(view, url)
                        override fun onPageFinished(view: WebView, url: String) {
                            embed(view, url)
                            if (!injected && url.startsWith(base) && url.endsWith("/health")) {
                                injected = true
                                view.evaluateJavascript(
                                    "sessionStorage.setItem('fraud_case', ${JSONObject.quote(caseJson)});location.replace('/result');",
                                    null,
                                )
                            }
                        }
                    }
                    loadUrl("$base/health")
                    webView = this
                }
            },
        )
        app.notice?.let { n -> Column(Modifier.padding(horizontal = Space.l).padding(top = Space.s)) { Banner(n.text, n.kind) { app.notice = null } } }
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            SecondaryButton("지우기", Modifier.weight(1f), icon = R.drawable.ic_trash) { confirmDelete = true }
            PrimaryButton(if (exporting) "만드는 중…" else "경찰 제출용 문서 만들기", Modifier.weight(2.2f), enabled = !exporting, icon = R.drawable.ic_file) { exportReport() }
        }
    }

    if (nextSteps) {
        NextStepsSheet(
            app,
            onDismiss = { nextSteps = false },
            onShareReport = { exportReport() }, // 조회 결과 등이 바뀌었을 수 있으니 매번 새로 만든다
            onShareBundle = {
                scope.launch {
                    val id = app.store.current.value?.caseId ?: return@launch
                    runCatching { withContext(Dispatchers.IO) { app.store.exportBundle(id) } }
                        .onSuccess { shareFile(context, it, "application/zip", "증거 원본 묶음 저장·공유") }
                }
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("모은 자료를 모두 지울까요?") },
            text = { Text("이 폰에 저장한 캡처·대화 파일·초안·문서가 지워지고 되돌릴 수 없어요. 필요하면 먼저 [경찰 제출용 문서 만들기]로 저장해 두세요.") },
            confirmButton = {
                TextButton({
                    confirmDelete = false
                    app.store.current.value?.caseId?.let(app.store::deleteCase)
                    WebStorage.getInstance().deleteAllData()
                    app.resetCase()
                    app.route = Route.HOME
                }) { Text("모두 지우기") }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("취소") } },
        )
    }
}

private fun fraudCaseJson(app: AppState): String {
    val files = app.store.current.value?.items.orEmpty().filterNot { it.excluded }.map { itemTitle(it) }
    val obj = buildJsonObject {
        put("payload", app.draft.toJson())
        put("result", app.analysis ?: JsonObject(emptyMap()))
        put("analysis_mode", "API")
        put("platform", app.draft.platform)
        put("files", JsonArray(files.map(::JsonPrimitive)))
    }
    return obj.toString()
}

/** 사건 자료 + 분석 + 더치트 조회 결과로 경찰 제출용 PDF 한 부를 만든다 (폰 안에서만). */
private fun makeReport(app: AppState): java.io.File {
    val m = app.store.current.value ?: error("모은 자료가 없어요")
    return PoliceReportPdf(m, app.draft, app.analysis, app.lookup, { app.store.file(m.caseId, it) }, ::itemTitle)
        .write(app.store.reportFile(m.caseId))
}

private fun shareFile(context: Context, file: java.io.File, type: String, title: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType(type)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, if (type == "application/pdf") "사이버사기 피해 신고 자료" else "리포트핏 증거 묶음")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(file.name, uri)
    context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private const val EMBED_CSS_JS =
    "if(!document.getElementById('rf-embed')){var s=document.createElement('style');s.id='rf-embed';" +
        "s.textContent='.skip-link,.site-header,.page-head .stepper,.page-head .disclaimer{display:none!important}.page-head{padding-top:8px!important}';" +
        "document.head.appendChild(s);}"
