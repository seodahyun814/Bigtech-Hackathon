package com.reportfit.agent.net

import com.reportfit.agent.BuildConfig
import com.reportfit.agent.store.EvidenceManifest
import com.reportfit.agent.store.ManifestJson
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody

/** 리포트핏 서버만 부른다. Claude API 키는 앱에 두지 않는다(ADR-004). */
class ApiClient(private val baseUrl: String = BuildConfig.API_BASE_URL) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    class ApiException(message: String) : IOException(message)

    /** 제외하지 않은 항목과 그 파일만 보낸다. 응답: {draft, evidence, field_sources, warnings, extraction_mode} */
    suspend fun extract(manifest: EvidenceManifest, fileOf: (String) -> File): JsonObject = withContext(Dispatchers.IO) {
        val kept = manifest.copy(items = manifest.items.filterNot { it.excluded })
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("manifest", ManifestJson.encodeToString(EvidenceManifest.serializer(), kept))
        val names = kept.items.flatMap { item -> item.images.filterNot { it.captureBlocked }.map { it.file } + listOfNotNull(item.file) }
        for (name in names.distinct()) {
            val f = fileOf(name)
            if (!f.exists()) continue
            val type = if (name.endsWith(".txt")) "text/plain" else "image/jpeg"
            body.addFormDataPart("files", name, f.asRequestBody(type.toMediaType()))
        }
        post("/api/evidence/extract", body.build())
    }

    /** 기존 분석 API. 초안(draft)을 그대로 보낸다. */
    suspend fun analyze(draft: JsonObject): JsonObject = withContext(Dispatchers.IO) {
        post("/api/analyze", draft.toString().toRequestBody("application/json".toMediaType()))
    }

    private fun post(path: String, body: okhttp3.RequestBody): JsonObject {
        val req = Request.Builder().url(baseUrl.trimEnd('/') + path).post(body).build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            if (!res.isSuccessful || obj == null) {
                val msg = obj?.get("error")?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                throw ApiException(msg ?: "서버에 연결하지 못했어요 (HTTP ${res.code})")
            }
            return obj
        }
    }
}
