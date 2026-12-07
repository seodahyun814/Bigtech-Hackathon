package com.reportfit.agent.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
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

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    var injected = false
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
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
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("사건 삭제", Modifier.weight(1f)) { confirmDelete = true }
            PrimaryButton("증거 묶음 저장·공유", Modifier.weight(1.4f), enabled = app.busy == null) {
                scope.launch {
                    val id = app.store.current.value?.caseId ?: return@launch
                    app.busy = "묶는 중…"
                    runCatching { withContext(Dispatchers.IO) { app.store.exportBundle(id) } }
                        .onSuccess { shareBundle(context, it) }
                        .onFailure { app.message = it.message }
                    app.busy = null
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("이 사건의 자료를 모두 지울까요?") },
            text = { Text("이 폰에 저장한 캡처·대화 파일·초안이 지워지고 되돌릴 수 없어요. 필요하면 먼저 [증거 묶음 저장·공유]로 보관하세요.") },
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

private fun shareBundle(context: Context, file: java.io.File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/zip")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, "리포트핏 증거 묶음")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(file.name, uri)
    context.startActivity(Intent.createChooser(send, "증거 묶음 저장·공유").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
