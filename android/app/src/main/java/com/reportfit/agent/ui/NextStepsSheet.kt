package com.reportfit.agent.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.reportfit.agent.R
import com.reportfit.agent.report.PoliceReportPdf
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

const val ECRM_URL = "https://ecrm.police.go.kr/minwon/main"

/** 문서를 만든 뒤 보여 주는 '다음에 할 일'. 순서는 서버 action_plan.next_actions(사건별 안내), 없으면 기본 3단계. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NextStepsSheet(app: AppState, onDismiss: () -> Unit, onShareReport: () -> Unit, onShareBundle: () -> Unit) {
    val context = LocalContext.current
    var lookupOpen by remember { mutableStateOf(false) }
    if (lookupOpen) { LookupSheet(app) { lookupOpen = false }; return }

    val actions = (app.analysis?.get("action_plan") as? JsonObject)?.get("next_actions") as? JsonArray
    val steps = actions.orEmpty().mapNotNull { it as? JsonObject }.map { a ->
        fun s(k: String) = (a[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        Triple(s("when"), s("title"), listOf(s("detail"), s("where")).filter(String::isNotBlank).joinToString("\n"))
    }.ifEmpty { PoliceReportPdf.DEFAULT_STEPS.map { (t, d) -> Triple("", t, d) } }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Brand.Surface) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Illustration(R.drawable.illus_done, 110.dp)
            Text("신고 자료를 만들었어요", style = MaterialTheme.typography.titleLarge, color = Brand.Navy)
            Text(
                "사건 개요·진술서 초안·증거 목록·대화 기록·캡처 화면을 PDF 한 부에 담았어요. 경찰에 낼 때는 원본 증거 묶음(zip)도 함께 내면 좋아요.",
                style = MaterialTheme.typography.bodyMedium, color = Brand.Text2,
            )
            Text("이제 이렇게 하세요", style = MaterialTheme.typography.titleMedium, color = Brand.Navy)
            steps.forEachIndexed { i, (whenLabel, title, desc) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (whenLabel.isNotBlank()) Pill(whenLabel)
                    StepRow(i + 1, title, desc.ifBlank { null })
                }
            }
            PrimaryButton("경찰에 온라인 신고하기", icon = R.drawable.ic_shield) { openUrl(context, ECRM_URL) }
            SecondaryButton("문서 다시 저장·공유", icon = R.drawable.ic_file) { onShareReport() }
            SecondaryButton("원본 증거 묶음(zip) 저장", icon = R.drawable.ic_share) { onShareBundle() }
            if (app.lookup == null) LinkButton("상대방 사기 이력 조회하고 문서에 넣기") { lookupOpen = true }
            Text(
                "PDF에는 상대방 계좌·연락처가 가리지 않고 들어 있어요. 경찰·은행 외에는 보내지 마세요.",
                style = MaterialTheme.typography.bodySmall, color = Brand.Text3,
            )
        }
    }
}
