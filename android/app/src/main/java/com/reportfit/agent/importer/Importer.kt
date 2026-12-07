package com.reportfit.agent.importer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.reportfit.agent.store.CaseStore
import com.reportfit.agent.store.EvidenceItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 접근성 수집 말고 사용자가 직접 넣는 자료: 카카오톡 '대화 내보내기' txt, 사진첩 이미지, 다른 앱에서 공유한 글·사진.
 * 모두 사건 폴더에 복사하고 해시를 남긴다. 서버가 카카오톡 내보내기 형식을 해석한다.
 */
class Importer(private val context: Context, private val store: CaseStore = CaseStore.get(context)) {
    data class Outcome(val added: Int, val message: String)

    suspend fun importKakaoFile(uri: Uri): Outcome = withContext(Dispatchers.IO) {
        val size = sizeOf(uri)
        if (size != null && size > MAX_TEXT_BYTES) return@withContext Outcome(0, "대화 파일이 너무 커요(2MB 초과). 최근 대화만 내보내 주세요.")
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext Outcome(0, "파일을 열지 못했어요.")
        importKakaoText(bytes.toString(Charsets.UTF_8))
    }

    suspend fun importKakaoText(raw: String): Outcome = withContext(Dispatchers.IO) {
        val text = raw.removePrefix("﻿").trim()
        if (text.isEmpty()) return@withContext Outcome(0, "비어 있는 대화예요.")
        if (text.toByteArray().size > MAX_TEXT_BYTES) return@withContext Outcome(0, "대화가 너무 길어요(2MB 초과). 최근 대화만 내보내 주세요.")
        val caseId = ensureCase()
        val (name, sha) = store.saveText(caseId, text)
        store.addItem(EvidenceItem(id = "", kind = EvidenceItem.KAKAO_EXPORT, sourceApp = "com.kakao.talk", sourceLabel = "카카오톡 내보내기", file = name, sha256 = sha))
        Outcome(1, "카카오톡 대화를 담았어요.")
    }

    suspend fun importImages(uris: List<Uri>): Outcome = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext Outcome(0, "선택한 사진이 없어요.")
        val caseId = ensureCase()
        val refs = uris.take(MAX_IMAGES).mapNotNull { uri ->
            runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                ?.let { store.saveImageBytes(caseId, it) }
        }
        if (refs.isEmpty()) return@withContext Outcome(0, "사진을 읽지 못했어요.")
        store.addItem(EvidenceItem(id = "", kind = EvidenceItem.GALLERY_IMAGE, sourceLabel = "사진", images = refs))
        val skipped = uris.size - refs.size
        Outcome(refs.size, "사진 ${refs.size}장을 담았어요." + if (skipped > 0) " ($skipped 장은 담지 못했어요)" else "")
    }

    /** 다른 앱의 [공유] 로 들어온 자료. 카카오톡 내보내기는 txt 파일 또는 글로 들어온다. */
    suspend fun importShare(intent: Intent): Outcome? {
        val type = intent.type ?: return null
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                val stream = intent.stream()
                when {
                    type.startsWith("image/") && stream != null -> importImages(listOf(stream))
                    stream != null -> importKakaoFile(stream)
                    else -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let { importKakaoText(it) }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = intent.streams()
                val images = uris.filter { context.contentResolver.getType(it)?.startsWith("image/") == true }
                val texts = uris - images.toSet()
                var added = 0
                val messages = mutableListOf<String>()
                if (images.isNotEmpty()) importImages(images).also { added += it.added; messages += it.message }
                texts.forEach { importKakaoFile(it).also { o -> added += o.added; messages += o.message } }
                Outcome(added, messages.joinToString(" "))
            }
            else -> null
        }
    }

    private fun ensureCase(): String = store.current.value?.caseId ?: store.start(null).caseId

    private fun sizeOf(uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun Intent.stream(): Uri? =
        if (Build.VERSION.SDK_INT >= 33) getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun Intent.streams(): List<Uri> =
        (if (Build.VERSION.SDK_INT >= 33) getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) else getParcelableArrayListExtra(Intent.EXTRA_STREAM))
            ?: emptyList()

    companion object {
        const val MAX_TEXT_BYTES = 2 * 1024 * 1024
        const val MAX_IMAGES = 20
    }
}
