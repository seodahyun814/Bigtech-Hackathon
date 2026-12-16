package com.reportfit.agent.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.reportfit.agent.R
import com.reportfit.agent.collect.AppProfile
import com.reportfit.agent.collect.CollectorService
import com.reportfit.agent.store.EvidenceItem
import com.reportfit.agent.store.Masking
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

const val ECRM_URL = "https://ecrm.police.go.kr/minwon/main"

/** 이 사건에서 다음 단계 안내에 넣을 값. 분석 결과(extracted_information)가 비면 초안·대화에서 찾는다. */
private class CaseFacts(app: AppState) {
    private val ex = app.analysis?.get("extracted_information") as? JsonObject
    private fun x(k: String) = (ex?.get(k) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private val text = app.draft.counterparty + "\n" + app.draft.chatHistory

    val date = app.draft.incidentDate.ifBlank { x("transaction_date").orEmpty() }
    val amount = (app.draft.amountValue ?: x("amount")?.toLongOrNull())?.let { "%,d원".format(it) }.orEmpty()
    val account = x("account_number") ?: Masking.accounts(text).firstOrNull().orEmpty()
    val bank = BANK.find(text)?.value.orEmpty()
    val seller = x("counterparty_name").orEmpty()
    val platform = app.draft.platform.ifBlank { x("platform").orEmpty() }
    val statement = (app.analysis?.get("statement_draft") as? JsonPrimitive)?.contentOrNull.orEmpty().ifBlank { app.draft.description }

    /** 은행에 전화할 때 읽을 내용. 화면에는 가려서, 복사는 그대로. */
    fun callScript(masked: Boolean): String = buildList {
        add("중고거래 사기로 돈을 보냈어요.")
        if (date.isNotBlank()) add("보낸 날: $date")
        if (amount.isNotBlank()) add("보낸 돈: $amount")
        if (account.isNotBlank()) {
            val acc = if (masked) Masking.mask(account) else account
            add("받은 계좌: " + if (bank.isBlank() || bank in account) acc else "$bank $acc")
        }
        if (seller.isNotBlank()) add("받는 사람(상대방): $seller")
    }.joinToString("\n")

    /**
     * 상대가 보낸 가짜 결제 링크에 카드 정보를 넣게 한 사건(돈은 은행 송금이 아니라 카드로 빠져나간다).
     * 서버 분석의 결제 방식이 우선이고, 없으면 대화에서 같은 표현을 찾는다(서버 action_plan.payment_kind 와 같은 판단).
     */
    val card = x("transaction_method")?.contains("카드 정보") == true || CARD.containsMatchIn(text)
    /** 계좌로 돈을 보낸 흔적. 카드 사건이 아니면 지금처럼 송금 사건으로 본다 */
    val bankSent = account.isNotBlank() || SENT.containsMatchIn(text) || !card
    /** 카드 정보만 넘어가고 송금은 없었던 사건 → 1단계를 카드사로 바꾼다 */
    val cardOnly get() = card && !bankSent

    /** 카드사에 전화할 때 읽을 내용 */
    fun cardScript(): String = buildList {
        add("중고거래 상대가 보낸 가짜 결제 링크에 카드 정보를 입력했어요.")
        add("카드 사용 정지와 재발급을 요청하고, 모르는 결제가 있으면 이의제기하고 싶어요.")
        if (date.isNotBlank()) add("거래한 날: $date")
        if (amount.isNotBlank()) add("거래 금액: $amount")
        if (seller.isNotBlank()) add("상대방: $seller" + if (platform.isNotBlank()) " ($platform)" else "")
    }.joinToString("\n")

    companion object {
        private val BANK = Regex("""[가-힣A-Za-z]{1,8}은행|카카오뱅크|토스뱅크|케이뱅크|새마을금고|우체국|신협""")
        private val CARD = Regex("""카드\s*(?:정보|번호|비밀번호)|카드로\s*결제|(?:보내(?:는|준|드린|드릴)|드리는|드린)\s*(?:링크|주소|URL)""")
        private val SENT = Regex("""(?:입금|송금|이체)\s*(?:했|완료|해\s*드렸|하였)|계좌로\s*(?:보냈|보내\s*드렸)""")
    }
}

/**
 * 분석·문서 뒤에 보여 주는 '다음에 할 일' (문서에는 넣지 않는다).
 * 단계마다 어디로·어떻게를 적고, 에이전트가 할 수 있는 일은 버튼 하나로 대신 한다.
 * - 2 캡처: 수집 오버레이로 게시글·프로필 화면을 담는다(사용자가 앱에서 [이 화면만 담기]를 누름 · Play 접근성 정책).
 * - 3 조회: 번호를 찾아 복사하고 조회 화면을 연다. 경찰민원24·더치트는 본인 로그인이 필요해 조회 자체는 사용자가 한다.
 */
@Composable
fun NextStepsScreen(app: AppState) {
    val context = LocalContext.current
    val case by app.store.current.collectAsState()
    val facts = remember(app.analysis, app.draft) { CaseFacts(app) }
    var lookupOpen by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val items = case?.items.orEmpty()
    val chats = items.count { it.chat?.messages?.isNotEmpty() == true || it.kind == EvidenceItem.KAKAO_EXPORT }
    // 에이전트 캡처를 시작한 뒤 새로 담긴 자료(화면 한 장·대화) 수
    // 처음 말로 시작했을 때 에이전트가 이미 게시글·프로필(화면 한 장씩)을 담았으면 그것도 센다
    val newShots = app.captureBaseline?.let { b -> items.drop(b).count { it.kind != EvidenceItem.KAKAO_EXPORT } }
        ?: items.count { it.kind == EvidenceItem.SINGLE_SCREEN }
    // 분석에 나온 거래 앱(당근·번개장터·KREAM·카카오톡). 앱 이름이 없으면, 이미 모은 자료가 나온 앱을 다시 연다
    val profile = AppProfile.REAL.firstOrNull { it.spoken?.containsMatchIn(facts.platform) == true }
        ?: items.firstNotNullOfOrNull { AppProfile.of(it.sourceApp) }
    val where = profile?.label ?: facts.platform.ifBlank { "거래한 앱" }

    fun done(id: String) = id in app.doneSteps
    val autoDone = mapOf("capture" to (newShots >= 2), "lookup" to (app.lookup?.anyChecked == true))
    fun isDone(id: String) = done(id) || autoDone[id] == true
    // 에이전트 결과로 끝난 단계(캡처 2장·조회 기록)는 수동으로 되돌리지 않는다.
    fun toggle(id: String) { if (autoDone[id] != true) app.doneSteps = if (done(id)) app.doneSteps - id else app.doneSteps + id }
    val order = listOf("bank", "capture", "lookup", "ecrm", "visit")
    val firstOpen = order.firstOrNull { !isDone(it) }

    fun agentCapture() {
        app.collectReturn = Route.NEXT
        app.captureBaseline = items.size
        val launch = profile?.let { context.packageManager.getLaunchIntentForPackage(it.packageName) }
        when {
            !CollectorService.isEnabled(context) -> app.route = if (app.consentGiven) Route.CHAT_GUIDE else Route.CONSENT
            launch != null -> context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            else -> app.route = Route.CHAT_GUIDE
        }
    }
    fun export() = app.scope.launch { busy = true; openReport(app); busy = false }

    Screen(
        onBack = { app.collectReturn = null; app.route = Route.RESULT },
        bottom = {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                SecondaryButton("원본 zip", Modifier.weight(1f)) { app.scope.launch { shareBundle(app, context) } }
                PrimaryButton(if (busy) "만드는 중…" else "경찰 제출용 문서 보기", Modifier.weight(2f), enabled = !busy, icon = R.drawable.ic_file) { export() }
            }
        },
    ) {
        Title("이제 이렇게\n하세요")
        Lead("위에서부터 하나씩 하면 돼요. ‘에이전트가 해요’ 표시가 있는 일은 싹다정리가 대신 해요.")
        Pill("5단계 중 ${order.count(::isDone)}단계 끝")
        app.notice?.let { Banner(it.text, it.kind) { app.notice = null } }

        // 1. 카드사(링크에 카드 정보만 넣은 사건) 또는 은행
        if (facts.cardOnly) StepCard(
            1, "bank", "지금 바로", "카드사에 카드 정지 요청", "에이전트가 전화로 말할 내용을 정리해 뒀어요",
            isDone("bank"), firstOpen == "bank", { toggle("bank") },
            where = "카드 뒷면의 카드사 고객센터 (카드사 앱 › 고객센터 › 분실, 도난 신고). 번호를 모르면 금융감독원 1332",
            how = listOf(
                "카드사 고객센터에 전화해 “가짜 결제 링크에 카드 정보를 입력했어요”라고 말해요.",
                "카드 사용 정지와 재발급을 요청해요.",
                "카드사 앱에서 승인 내역을 보고, 모르는 결제가 있으면 부정사용 이의제기(결제 취소)를 신청해요.",
                "상대가 보낸 링크는 다시 누르지 말고 주소만 복사해 두세요.",
            ),
            note = "카드 정보가 넘어가면 나중에 다른 곳에서 결제될 수 있어요. 결제가 아직 없어도 정지부터 해 두세요. 오늘 안에 경찰 신고(4단계)도 해 주세요.",
        ) {
            ScriptBox("말할 내용", facts.cardScript())
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                SecondaryButton("내용 복사", Modifier.weight(1f), icon = R.drawable.ic_file) { copyText(context, facts.cardScript(), "말할 내용을 복사했어요.") }
                SecondaryButton("1332 전화", Modifier.weight(1f), icon = R.drawable.ic_device) { dial(context, "1332") }
            }
        } else StepCard(
            1, "bank", "지금 바로", "내 은행에 사기 피해 알리기", "에이전트가 전화로 말할 내용을 정리해 뒀어요",
            isDone("bank"), firstOpen == "bank", { toggle("bank") },
            where = "돈을 보낸 내 은행 고객센터 (은행 앱 › 고객센터 › 전화 상담). 번호를 모르면 금융감독원 1332",
            how = listOf(
                "은행 고객센터에 전화해 “중고거래 사기로 돈을 보냈어요”라고 말해요.",
                "아래 ‘말할 내용’을 그대로 읽어 주세요.",
                "받은 계좌에 지급정지 등 할 수 있는 조치가 있는지 물어봐요.",
                "상담원 이름과 통화 시각을 메모해 두세요.",
            ),
            note = "중고거래 같은 물품 사기는 보이스피싱과 달리 은행이 바로 지급정지를 못 할 수 있어요. 그래서 오늘 안에 경찰 신고(4단계)도 꼭 해 주세요." +
                if (facts.card) " 상대가 보낸 링크에 카드 정보도 입력했다면 카드사에도 바로 정지를 요청하세요." else "",
        ) {
            ScriptBox("말할 내용", facts.callScript(masked = true))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                SecondaryButton("내용 복사", Modifier.weight(1f), icon = R.drawable.ic_file) { copyText(context, facts.callScript(masked = false), "말할 내용을 복사했어요.") }
                SecondaryButton("1332 전화", Modifier.weight(1f), icon = R.drawable.ic_device) { dial(context, "1332") }
            }
        }

        // 2. 캡처 (에이전트)
        StepCard(
            2, "capture", "지금 바로", "$where 게시글과 상대 프로필 캡처", "에이전트가 캡처해요",
            isDone("capture"), firstOpen == "capture", { toggle("capture") },
            where = "$where 앱 › 판매 게시글, 상대방 프로필",
            how = listOf(
                "[에이전트로 캡처하기]를 누르면 $where 앱이 열려요.",
                "판매 게시글을 열고 화면 오른쪽 [이 화면만 담기]를 눌러요.",
                "상대방 프로필도 열고 [이 화면만 담기]를 눌러요.",
                "[싹다정리로 돌아가기]를 누르면 이 화면으로 돌아와요.",
            ),
            note = "상대가 탈퇴하거나 글을 지우면 다시 볼 수 없어요. 대화는 이미 ${chats}개 담아 뒀어요." +
                if (!CollectorService.isEnabled(context)) " 처음 한 번은 ‘증거 모으기’를 켜는 안내가 먼저 나와요." else "",
        ) {
            if (newShots > 0) Banner("에이전트가 화면 ${newShots}장을 담았어요." + if (newShots < 2) " 게시글과 프로필을 모두 담아 주세요." else "", if (newShots >= 2) BannerKind.OK else BannerKind.INFO)
            PrimaryButton("에이전트로 캡처하기", icon = R.drawable.ic_sparkle) { agentCapture() }
        }

        // 3. 조회 (에이전트가 준비)
        StepCard(
            3, "lookup", "오늘 안에", "상대방 사기 신고 이력 조회", "에이전트가 번호를 찾아 준비해요",
            isDone("lookup"), firstOpen == "lookup", { toggle("lookup") },
            where = "경찰민원24 › 사이버 사기 피해신고 이력조회 (로그인 필요), 더치트 웹 검색",
            how = listOf(
                "[조회 준비]에서 에이전트가 대화에서 찾은 번호를 확인해요.",
                "[경찰청에서 조회]를 누르면 번호가 복사되고 조회 화면이 열려요.",
                "[조회하기] › 로그인한 뒤 번호 칸에 붙여 넣고 조회해요.",
                "돌아와서 결과를 고르면 경찰 제출용 문서에 들어가요.",
            ),
            note = "경찰 사이트는 본인 로그인이 필요해서 로그인과 [조회] 버튼은 직접 눌러 주세요.",
        ) {
            app.lookup?.let { l ->
                Banner("경찰청: ${l.police.label}, 더치트: ${l.thecheat.label}", if (l.anyFound) BannerKind.ERROR else BannerKind.OK)
            }
            PrimaryButton(if (app.lookup == null) "조회 준비" else "조회 결과 고치기", icon = R.drawable.ic_shield) { lookupOpen = true }
        }

        // 4. ECRM
        StepCard(
            4, "ecrm", "오늘 안에", "경찰에 온라인 신고 (임시접수)", null,
            isDone("ecrm"), firstOpen == "ecrm", { toggle("ecrm") },
            where = "경찰청 사이버범죄 신고시스템(ECRM) › [신고하기]",
            how = listOf(
                "[ECRM 열기] › 첫 화면 [신고하기] › 절차 안내에서 [확인]",
                "개인정보 수집과 이용에 동의하고 휴대전화로 본인인증",
                if (facts.cardOnly) "신고서에 피해 일시, 장소(게시글 주소), 상대가 보낸 결제 링크, 범행 방법을 적어요. [진술서 복사]로 붙여 넣으면 돼요."
                else "신고서에 피해 일시, 장소(게시글 주소), 계좌번호, 은행명, 범행 방법을 적어요. [진술서 복사]로 붙여 넣으면 돼요.",
                if (facts.cardOnly) "대화 캡처, 카드 승인 내역, 경찰 제출용 문서(PDF)를 첨부해요."
                else "대화 캡처, 이체확인증, 경찰 제출용 문서(PDF)를 첨부해요.",
                "접수번호를 메모해 두세요.",
            ),
            note = "온라인 접수는 ‘임시접수’예요. 경찰서에 가서 진술해야 정식 접수가 돼요(5단계). 신고는 피해자 본인만 할 수 있어요.",
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                SecondaryButton("진술서 복사", Modifier.weight(1f), icon = R.drawable.ic_file) { copyText(context, facts.statement, "진술서를 복사했어요. 신고서 내용 칸에 붙여 넣으세요.") }
                PrimaryButton("ECRM 열기", Modifier.weight(1f), icon = R.drawable.ic_shield) { openUrl(context, ECRM_URL) }
            }
        }

        // 5. 경찰서
        StepCard(
            5, "visit", "신고 후", "경찰서 방문 (정식접수)", null,
            isDone("visit"), firstOpen == "visit", { toggle("visit") },
            where = "관할 경찰서 (평일 오전 9시~오후 6시)",
            how = listOf(
                "평일 낮에 관할 경찰서에 가요. 야간이나 주말에 가려면 182(유료)로 먼저 전화해 시간을 맞춰요.",
                "가져갈 것: 신분증, 경찰 제출용 문서(PDF), " + (if (facts.cardOnly) "카드 승인 내역" else "이체확인증") + ", 대화가 남아 있는 휴대폰",
                "온라인 임시접수 번호를 말하고 진술해요.",
            ),
            note = "대화방과 거래 앱 계정은 수사가 끝날 때까지 지우지 마세요.",
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                SecondaryButton("가까운 경찰서", Modifier.weight(1f), icon = R.drawable.ic_store) { openUrl(context, "geo:0,0?q=" + Uri.encode("경찰서")) }
                SecondaryButton("182 전화", Modifier.weight(1f), icon = R.drawable.ic_device) { dial(context, "182") }
            }
        }
    }

    if (lookupOpen) LookupSheet(app) { lookupOpen = false }
}

@Composable
private fun StepCard(
    n: Int, id: String, whenLabel: String, title: String, agent: String?,
    done: Boolean, openByDefault: Boolean, onToggle: () -> Unit,
    where: String, how: List<String>, note: String?,
    actions: @Composable () -> Unit,
) {
    var open by remember(id, openByDefault) { mutableStateOf(openByDefault) }
    AppCard {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(if (done) Brand.Ok else Brand.Navy),
                contentAlignment = Alignment.Center,
            ) {
                if (done) Icon(painterResource(R.drawable.ic_check), "완료", tint = Color.White, modifier = Modifier.size(18.dp))
                else Text("$n", style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(whenLabel)
                    if (agent != null && id in AGENT_STEPS) Pill("에이전트가 해요", bg = Brand.WarnBg, fg = Brand.Warn)
                }
                Text(title, style = MaterialTheme.typography.titleMedium, color = if (done) Brand.Text3 else Brand.Navy)
            }
            Icon(painterResource(R.drawable.ic_chevron_right), null, tint = Brand.Text3, modifier = Modifier.padding(start = 4.dp))
        }
        AnimatedVisibility(open) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                if (agent != null) Text("✦ $agent", style = MaterialTheme.typography.labelLarge, color = Brand.Warn)
                Label("어디로")
                Text(where, style = MaterialTheme.typography.bodyLarge, color = Brand.Navy)
                Label("어떻게")
                how.forEachIndexed { i, line ->
                    Row {
                        Text("${i + 1}.", style = MaterialTheme.typography.bodyMedium, color = Brand.Teal600, modifier = Modifier.width(22.dp))
                        Text(line, style = MaterialTheme.typography.bodyMedium, color = Brand.Text2, modifier = Modifier.weight(1f))
                    }
                }
                note?.let { Banner(it, BannerKind.INFO) }
                actions()
                if (done && id in AGENT_STEPS) Text("에이전트가 끝냈어요", style = MaterialTheme.typography.labelLarge, color = Brand.Ok, modifier = Modifier.align(Alignment.End))
                else TextButton(onClick = onToggle, modifier = Modifier.align(Alignment.End)) {
                    Text(if (done) "다시 할 일로 돌리기" else "이 단계 끝냈어요", color = Brand.Teal600)
                }
            }
        }
    }
}

/** 에이전트가 직접 하는 단계 (나머지는 사용자가 하고 에이전트는 준비만 돕는다). */
private val AGENT_STEPS = setOf("capture", "lookup")

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelMedium, color = Brand.Text3)

@Composable
private fun ScriptBox(label: String, text: String) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.Bg).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Label(label)
        Text(text, style = MaterialTheme.typography.bodyLarge, color = Brand.Navy)
    }
}

/** 전화 앱에 번호만 띄운다(바로 걸지 않음). */
private fun dial(context: Context, number: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
