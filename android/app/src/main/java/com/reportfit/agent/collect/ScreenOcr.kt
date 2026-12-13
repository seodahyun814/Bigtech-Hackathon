package com.reportfit.agent.collect

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * 폰 안에서 화면 글자를 읽는다(ML Kit 한국어 모델, 앱에 내장 · 네트워크로 보내지 않음).
 * 접근성 트리에 글자가 나오지 않는 화면에서 상대 이름을 찾아 누를 때만 쓴다.
 */
object ScreenOcr {
    private val recognizer by lazy { TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build()) }

    /** 화면 속 글자 줄과 그 위치(화면 좌표). 모델을 못 쓰면 빈 목록. */
    suspend fun lines(bitmap: Bitmap): List<Pair<String, Rect>> = suspendCancellableCoroutine { cont ->
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { text ->
                cont.resume(text.textBlocks.flatMap { b -> b.lines.mapNotNull { l -> l.boundingBox?.let { l.text to it } } })
            }
            .addOnFailureListener { cont.resume(emptyList()) }
    }
}
