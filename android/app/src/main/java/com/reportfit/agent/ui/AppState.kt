package com.reportfit.agent.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.reportfit.agent.net.ApiClient
import com.reportfit.agent.store.CaseStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

enum class Route { HOME, CONSENT, METHOD, CHAT_GUIDE, KAKAO_GUIDE, REVIEW, DRAFT, RESULT, NEXT, REPORT }

/** 오래 걸리는 작업. 진행 중이면 화면 전체를 기다림 화면으로 바꾼다. */
enum class Working { IMPORT, EXTRACT, ANALYZE }

data class AppNotice(val text: String, val kind: BannerKind = BannerKind.INFO)

/** 사용자가 고칠 수 있는 신고 초안. 서버 AnalyzeRequest 와 같은 필드. */
data class DraftForm(
    val fraudType: String = "중고거래 사기",
    val description: String = "",
    val incidentDate: String = "",
    val amount: String = "",
    val counterparty: String = "",
    val platform: String = "",
    val chatHistory: String = "",
) {
    val amountValue get() = amount.filter { it.isDigit() }.toLongOrNull()
    val dateValid get() = incidentDate.isBlank() || Regex("""\d{4}-\d{2}-\d{2}""").matches(incidentDate.trim())

    fun toJson(): JsonObject = buildJsonObject {
        put("fraud_type", fraudType)
        put("description", description.trim())
        put("incident_date", incidentDate.trim().ifEmpty { null }?.let(::JsonPrimitive) ?: JsonNull)
        put("amount", amountValue?.let(::JsonPrimitive) ?: JsonNull)
        put("counterparty_info", counterparty.trim())
        put("platform", platform.trim())
        put("chat_history", chatHistory.trim())
    }

    companion object {
        fun from(draft: JsonObject?): DraftForm {
            fun s(k: String) = draft?.get(k)?.let { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
            return DraftForm(
                fraudType = s("fraud_type").ifEmpty { "중고거래 사기" },
                description = s("description"),
                incidentDate = s("incident_date"),
                amount = s("amount").toLongOrNull()?.let { "%,d".format(it) }.orEmpty(),
                counterparty = s("counterparty_info"),
                platform = s("platform"),
                chatHistory = s("chat_history"),
            )
        }
    }
}

data class EvidenceNote(val itemId: String, val label: String, val why: String)

/** 앱 화면 상태. 화면 회전 등으로 Activity 가 다시 만들어져도 유지되도록 프로세스에 하나만 둔다. */
class AppState private constructor(context: Context) {
    val store = CaseStore.get(context)
    val api = ApiClient()
    private val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    var route by mutableStateOf(if (store.current.value != null) Route.METHOD else Route.HOME)
    /** 화면이 바뀌어도(기다림 화면으로 넘어가도) 끊기면 안 되는 작업용. 앱 프로세스와 수명이 같다. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var working by mutableStateOf<Working?>(null)
    var notice by mutableStateOf<AppNotice?>(null)
    var draft by mutableStateOf(DraftForm())
    var notes by mutableStateOf(emptyList<EvidenceNote>())
    var warnings by mutableStateOf(emptyList<String>())
    var extractionMode by mutableStateOf<String?>(null)
    var analysis by mutableStateOf<JsonObject?>(null)
    /** 사용자가 경찰청·더치트에서 직접 조회하고 적어 둔 결과. 경찰 제출 문서에 함께 넣는다. */
    var lookup by mutableStateOf<LookupRecord?>(null)
    /** '다음에 할 일'에서 에이전트 캡처를 시작했으면, 모으기를 마치고 돌아올 화면(NEXT). 보통은 null → 방법 고르기. */
    var collectReturn by mutableStateOf<Route?>(null)
    /** 에이전트 캡처를 시작할 때의 자료 수. 이후에 늘어난 화면을 '방금 담은 화면'으로 센다. */
    var captureBaseline by mutableStateOf<Int?>(null)
    /** '다음에 할 일'에서 사용자가 끝냈다고 표시한 단계 id. */
    var doneSteps by mutableStateOf(emptySet<String>())
    /** 경찰 제출용 문서를 한 번 만들었는지. 만든 뒤에는 결과 화면에서 바로 '다음에 할 일'로 간다. */
    var reportMade by mutableStateOf(false)
    /** 마지막으로 만든 경찰 제출용 문서. 문서 보기 화면이 이 파일을 그린다. */
    var reportFile by mutableStateOf<java.io.File?>(null)
    /** onResume 마다 올라가는 숫자. 접근성 설정을 켜고 돌아왔는지 다시 확인하는 데 쓴다. */
    var resumeTick by mutableIntStateOf(0)
    /** 에이전트가 자료를 다 모으고 돌아오면 true. 자료 확인 화면이 바로 AI 정리를 시작한다. */
    var autoExtract by mutableStateOf(false)
    /** 말로 시작했지만 아직 동의·권한이 없어 기다리는 에이전트 일. 권한이 켜지면 바로 시작한다. */
    var pendingMission by mutableStateOf<com.reportfit.agent.collect.AgentTarget?>(null)
    /** 빠른 설정 타일·바로가기에서 들어왔을 때 첫 화면이 바로 음성 입력을 시작하게 한다. */
    var autoVoice by mutableStateOf(false)
    /** 디버그 빌드 전용: adb 로 넘긴 문장(say)을 말한 것처럼 바로 시작한다(기기 테스트용) */
    var autoSay by mutableStateOf<String?>(null)

    var consentGiven: Boolean
        get() = prefs.getBoolean("a11y_consent", false)
        set(v) = prefs.edit().putBoolean("a11y_consent", v).apply()

    fun applyExtract(res: JsonObject) {
        draft = DraftForm.from(res["draft"]?.jsonObject)
        notes = res["evidence"]?.jsonArray.orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            EvidenceNote(o.str("item_id"), o.str("label"), o.str("why"))
        }
        warnings = (res["warnings"] as? JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }
        extractionMode = res["extraction_mode"]?.jsonPrimitive?.contentOrNull
    }

    fun resetCase() {
        draft = DraftForm(); notes = emptyList(); warnings = emptyList(); extractionMode = null; analysis = null; lookup = null; collectReturn = null; captureBaseline = null; doneSteps = emptySet(); reportMade = false; reportFile = null; notice = null; autoExtract = false; pendingMission = null
    }

    companion object {
        @Volatile private var instance: AppState? = null
        fun get(context: Context) = instance ?: synchronized(this) { instance ?: AppState(context.applicationContext).also { instance = it } }
    }
}

private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
