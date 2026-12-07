package com.reportfit.agent.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.security.MessageDigest
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 사건별 수집 자료를 앱 전용 저장소에만 보관한다. 다른 앱은 읽을 수 없고, 앱을 지우면 함께 지워진다.
 *
 * filesDir/cases/{caseId}/manifest.json, captures/0001.jpg …, imports/kakao_1.txt
 */
class CaseStore private constructor(private val context: Context) {

    private val root = File(context.filesDir, "cases")
    private val prefs = context.getSharedPreferences("case_store", Context.MODE_PRIVATE)
    private val lock = Any()

    private val _current = MutableStateFlow(loadCurrent())
    /** 지금 진행 중인 사건. 사용자가 홈에서 시작해야 생기며, 수집 버튼(오버레이)도 이때만 보인다. */
    val current: StateFlow<EvidenceManifest?> = _current.asStateFlow()

    fun start(voiceNote: String?): EvidenceManifest = synchronized(lock) {
        val id = "c_" + OffsetDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
        val m = EvidenceManifest(caseId = id, createdAt = now(), voiceNote = voiceNote?.takeIf { it.isNotBlank() })
        dir(id).mkdirs()
        save(m)
        prefs.edit().putString(KEY_CURRENT, id).apply()
        m
    }

    fun setVoiceNote(note: String) = update { it.copy(voiceNote = note.ifBlank { null }) }

    /** 캡처 이미지를 JPEG(긴 변 1600px 이하)로 저장하고 해시를 계산한다. */
    fun saveImage(caseId: String, bitmap: Bitmap): ImageRef = synchronized(lock) {
        val capturesDir = File(dir(caseId), "captures").apply { mkdirs() }
        val n = (capturesDir.list()?.size ?: 0) + 1
        val name = "captures/%04d.jpg".format(n)
        val scaled = scaleDown(bitmap, MAX_EDGE)
        val file = File(dir(caseId), name)
        file.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        if (scaled !== bitmap) scaled.recycle()
        ImageRef(file = name, sha256 = sha256(file))
    }

    /** 사진 선택기·공유로 받은 이미지. 서버 한도(2MB)에 맞게 다시 인코딩한다. */
    fun saveImageBytes(caseId: String, bytes: ByteArray): ImageRef? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (opts.outWidth <= 0) return null
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / sample > MAX_EDGE * 2) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        return saveImage(caseId, bmp).also { bmp.recycle() }
    }

    fun saveText(caseId: String, text: String): Pair<String, String> = synchronized(lock) {
        val importsDir = File(dir(caseId), "imports").apply { mkdirs() }
        val name = "imports/kakao_%d.txt".format((importsDir.list()?.size ?: 0) + 1)
        val file = File(dir(caseId), name)
        file.writeText(text, Charsets.UTF_8)
        name to sha256(file)
    }

    fun addItem(item: EvidenceItem) = update { m ->
        m.copy(items = m.items + item.copy(id = "i${m.items.size + 1}", capturedAt = item.capturedAt ?: now()))
    }

    fun setExcluded(itemId: String, excluded: Boolean) = update { m ->
        m.copy(items = m.items.map { if (it.id == itemId) it.copy(excluded = excluded) else it })
    }

    fun file(caseId: String, name: String) = File(dir(caseId), name)

    /** 원본 캡처 + manifest + 해시 목록을 ZIP으로 묶는다(증거 묶음). */
    fun exportBundle(caseId: String): File {
        val m = read(caseId) ?: error("사건이 없습니다")
        val out = File(File(context.cacheDir, "bundles").apply { mkdirs() }, "reportfit_$caseId.zip")
        ZipOutputStream(out.outputStream()).use { zip ->
            dir(caseId).walkTopDown().filter { it.isFile }.forEach { f ->
                zip.putNextEntry(ZipEntry(f.relativeTo(dir(caseId)).invariantSeparatorsPath))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("hashes.txt"))
            zip.write(hashList(m).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return out
    }

    /** 경찰 제출용 문서(PDF)를 둘 곳. 공유(FileProvider bundles/)에 쓰고, 사건을 지우면 함께 지운다. */
    fun reportFile(caseId: String) = File(File(context.cacheDir, "bundles").apply { mkdirs() }, "reportfit_${caseId}_police.pdf")

    fun deleteCase(caseId: String) = synchronized(lock) {
        dir(caseId).deleteRecursively()
        File(context.cacheDir, "bundles/reportfit_$caseId.zip").delete()
        File(context.cacheDir, "bundles/reportfit_${caseId}_police.pdf").delete()
        if (prefs.getString(KEY_CURRENT, null) == caseId) {
            prefs.edit().remove(KEY_CURRENT).apply()
            _current.value = null
        }
    }

    fun read(caseId: String): EvidenceManifest? =
        File(dir(caseId), "manifest.json").takeIf { it.exists() }?.let { ManifestJson.decodeFromString<EvidenceManifest>(it.readText()) }

    private fun update(change: (EvidenceManifest) -> EvidenceManifest) = synchronized(lock) {
        val m = _current.value ?: return@synchronized
        save(change(m))
    }

    private fun save(m: EvidenceManifest) {
        val f = File(dir(m.caseId), "manifest.json")
        val tmp = File(f.parentFile, "manifest.json.tmp")
        tmp.writeText(ManifestJson.encodeToString(EvidenceManifest.serializer(), m))
        tmp.renameTo(f) || run { f.delete(); tmp.renameTo(f) }
        _current.value = m
    }

    private fun loadCurrent(): EvidenceManifest? = prefs.getString(KEY_CURRENT, null)?.let { runCatching { read(it) }.getOrNull() }

    private fun dir(caseId: String) = File(root, caseId)

    companion object {
        private const val KEY_CURRENT = "current_case"
        private const val MAX_EDGE = 1600

        @Volatile private var instance: CaseStore? = null
        fun get(context: Context): CaseStore = instance ?: synchronized(this) {
            instance ?: CaseStore(context.applicationContext).also { instance = it }
        }

        fun now(): String = OffsetDateTime.now().withNano(0).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

        fun sha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }

        fun hashList(m: EvidenceManifest): String = buildString {
            appendLine("싹다정리 증거 묶음 · 사건 ${m.caseId} · 만든 시각 ${m.createdAt}")
            appendLine("각 파일은 저장 직후 SHA-256 해시를 기록했습니다. 파일이 바뀌면 해시가 달라집니다.")
            appendLine()
            m.items.forEach { item ->
                item.images.forEach { appendLine("${it.sha256 ?: "(화면 보호로 캡처 안 됨)"}  ${it.file}  (${item.id} ${item.kind} ${item.sourceLabel ?: ""} ${item.capturedAt ?: ""})") }
                if (item.file != null && item.sha256 != null) appendLine("${item.sha256}  ${item.file}  (${item.id} ${item.kind})")
            }
        }

        private fun scaleDown(b: Bitmap, maxEdge: Int): Bitmap {
            val edge = maxOf(b.width, b.height)
            if (edge <= maxEdge) return b
            val r = maxEdge.toFloat() / edge
            return Bitmap.createScaledBitmap(b, (b.width * r).toInt(), (b.height * r).toInt(), true)
        }
    }
}
