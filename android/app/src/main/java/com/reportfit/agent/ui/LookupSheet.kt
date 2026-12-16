package com.reportfit.agent.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.reportfit.agent.R
import com.reportfit.agent.store.Masking
import java.time.LocalDate

/** 경찰청 '사이버사기 피해 신고 이력 조회'(공식·무료) */
const val POLICE_LOOKUP_URL = "https://minwon24.police.go.kr/cvlcpt/cvlcptGdInfo.do?cvlcptId=MW-806"
/** 더치트 웹 검색(무료 회원 검색). 유료 API 는 쓰지 않는다. */
const val THECHEAT_SITE_URL = "https://thecheat.co.kr/rb/?mod=_search"

enum class LookupCheck(val label: String) { NONE("조회 안 함"), FOUND("피해 신고 있음"), CLEAN("조회 결과 없음") }

/** 사용자가 직접 조회하고 적어 둔 결과. 경찰 제출 문서에 그대로 들어간다. */
data class LookupRecord(
    val phone: String,
    val account: String,
    val police: LookupCheck,
    val thecheat: LookupCheck,
    val checkedOn: LocalDate = LocalDate.now(),
) {
    val anyFound get() = police == LookupCheck.FOUND || thecheat == LookupCheck.FOUND
    val anyChecked get() = police != LookupCheck.NONE || thecheat != LookupCheck.NONE
}

/**
 * 상대방 전화·계좌 사기 이력 조회 도우미.
 * 유료 API·사이트 긁어 오기 없이, 자료에서 찾은 번호를 미리 채워 복사해 주고 경찰청·더치트 조회 화면을 열어 준다.
 * 사용자가 본 결과를 고르면 문서에 넣는다. 싹다정리는 이 번호를 어디에도 보내지 않는다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LookupSheet(app: AppState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prev = app.lookup
    val source = app.draft.counterparty + "\n" + app.draft.chatHistory
    var phone by remember { mutableStateOf(prev?.phone ?: Masking.phones(source).firstOrNull().orEmpty()) }
    var account by remember {
        mutableStateOf(prev?.account ?: (Masking.accounts(app.draft.counterparty).firstOrNull() ?: Masking.accounts(source).firstOrNull().orEmpty()))
    }
    var police by remember { mutableStateOf(prev?.police ?: LookupCheck.NONE) }
    var cheat by remember { mutableStateOf(prev?.thecheat ?: LookupCheck.NONE) }

    fun copyAndOpen(url: String) {
        val n = phone.ifBlank { account }.filter(Char::isDigit)
        if (n.isNotEmpty()) copyText(context, n)
        openUrl(context, url)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Brand.Surface) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)
                .navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("상대방 사기 이력 조회", style = MaterialTheme.typography.titleLarge, color = Brand.Navy)
            Text(
                "경찰청과 더치트에서 무료로 확인할 수 있어요. 자료에서 찾은 번호를 채워 뒀어요. 버튼을 누르면 번호를 복사하고 조회 화면을 열어요.",
                style = MaterialTheme.typography.bodyMedium, color = Brand.Text2,
            )
            OutlinedTextField(
                value = phone, onValueChange = { phone = it }, label = { Text("상대방 전화번호") },
                singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            OutlinedTextField(
                value = account, onValueChange = { account = it }, label = { Text("상대방 계좌번호") },
                singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )

            AppCard {
                Text("① 경찰청 사기 피해 신고 이력", style = MaterialTheme.typography.titleMedium, color = Brand.Navy)
                Text("경찰에 사기 피해로 신고된 전화번호나 계좌인지 알려 주는 공식 조회예요. 열린 화면에서 [조회하기] › 로그인 › 번호 붙여 넣기 순서로 해요.", style = MaterialTheme.typography.bodySmall, color = Brand.Text2)
                SecondaryButton("경찰청에서 조회 (번호 복사)", icon = R.drawable.ic_shield) { copyAndOpen(POLICE_LOOKUP_URL) }
                ResultChips(police) { police = it }
            }
            AppCard {
                Text("② 더치트 웹 검색", style = MaterialTheme.typography.titleMedium, color = Brand.Navy)
                Text("피해자들이 직접 올린 사례를 찾아봐요. 더치트 회원 가입(무료)이 필요할 수 있어요.", style = MaterialTheme.typography.bodySmall, color = Brand.Text2)
                SecondaryButton("더치트에서 조회 (번호 복사)", icon = R.drawable.ic_eye) { copyAndOpen(THECHEAT_SITE_URL) }
                ResultChips(cheat) { cheat = it }
            }
            InfoRow(R.drawable.ic_lock, "조회는 회원님이 직접 해요. 싹다정리는 이 번호를 서버나 다른 곳으로 보내지 않아요.")
            Text("이력이 없어도 안전하다는 뜻은 아니에요. 신고가 아직 안 된 번호일 수 있어요.", style = MaterialTheme.typography.bodySmall, color = Brand.Text3)
            PrimaryButton("조회 결과를 신고 문서에 넣기", icon = R.drawable.ic_check, enabled = phone.isNotBlank() || account.isNotBlank()) {
                app.lookup = LookupRecord(phone.trim(), account.trim(), police, cheat)
                onDismiss()
            }
        }
    }
}

@Composable
private fun ResultChips(value: LookupCheck, onChange: (LookupCheck) -> Unit) {
    Text("조회해 보니", style = MaterialTheme.typography.bodySmall, color = Brand.Text3)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(LookupCheck.FOUND, LookupCheck.CLEAN).forEach { c ->
            FilterChip(
                selected = value == c,
                onClick = { onChange(if (value == c) LookupCheck.NONE else c) },
                label = { Text(if (c == LookupCheck.FOUND) "신고 있음" else "결과 없음") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = if (c == LookupCheck.FOUND) Brand.BadBg else Brand.Teal50,
                    selectedLabelColor = if (c == LookupCheck.FOUND) Brand.Bad else Brand.Teal600,
                ),
            )
        }
    }
}

fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Toast.makeText(context, "브라우저를 열지 못했어요.", Toast.LENGTH_SHORT).show() }
}

fun copyText(context: Context, text: String, toast: String = "번호를 복사했어요. 검색창에 붙여 넣으세요.") {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("싹다정리", text))
    Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
}
