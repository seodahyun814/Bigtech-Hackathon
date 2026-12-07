package com.reportfit.agent.store

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 사건 하나의 수집 기록. 폰에 manifest.json 으로 저장하고, 그대로 서버(/api/evidence/extract)에 보낸다.
 * 서버 스키마 backend/schemas/evidence.py 와 필드 이름을 맞춘다. (docs/android/02-technical-spec.md §4)
 */
@Serializable
data class EvidenceManifest(
    @SerialName("schema_version") val schemaVersion: Int = 1,
    @SerialName("case_id") val caseId: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("voice_note") val voiceNote: String? = null,
    @SerialName("fraud_type") val fraudType: String = "used_goods",
    val items: List<EvidenceItem> = emptyList(),
)

@Serializable
data class EvidenceItem(
    val id: String,
    val kind: String, // chat_scroll | single_screen | gallery_image | kakao_export
    @SerialName("source_app") val sourceApp: String? = null,
    @SerialName("source_label") val sourceLabel: String? = null,
    @SerialName("captured_at") val capturedAt: String? = null,
    val images: List<ImageRef> = emptyList(),
    val chat: ChatCapture? = null,
    @SerialName("screen_text") val screenText: List<String> = emptyList(),
    val file: String? = null,
    val sha256: String? = null,
    val excluded: Boolean = false,
) {
    companion object {
        const val CHAT_SCROLL = "chat_scroll"
        const val SINGLE_SCREEN = "single_screen"
        const val GALLERY_IMAGE = "gallery_image"
        const val KAKAO_EXPORT = "kakao_export"
    }
}

@Serializable
data class ImageRef(
    val file: String,
    val sha256: String? = null, // 화면 보호로 캡처가 막히면 비어 있다
    @SerialName("capture_blocked") val captureBlocked: Boolean = false,
)

@Serializable
data class ChatCapture(
    val title: String? = null,
    val counterpart: String? = null,
    val messages: List<ChatMessage> = emptyList(),
)

@Serializable
data class ChatMessage(
    val side: String = "unknown", // me | other | unknown
    val text: String,
    @SerialName("time_label") val timeLabel: String? = null,
    @SerialName("date_label") val dateLabel: String? = null,
)

val ManifestJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
    prettyPrint = false
}
