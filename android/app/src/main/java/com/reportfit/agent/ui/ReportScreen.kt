package com.reportfit.agent.ui

import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.reportfit.agent.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 경찰 제출용 문서(PDF)를 앱 안에서 바로 보여 준다. 다른 PDF 앱이 없어도 되도록 PdfRenderer 로 쪽마다 그림을 그린다.
 * 저장·전송은 아래 [저장·공유] 로 하고, 뒤로 가면 '다음에 할 일'로 간다.
 */
@Composable
fun ReportScreen(app: AppState) {
    val context = LocalContext.current
    val file = app.reportFile
    var pages by remember(file) { mutableStateOf<List<Bitmap>?>(null) }
    var failed by remember(file) { mutableStateOf(false) }

    LaunchedEffect(file) {
        if (file == null) { failed = true; return@LaunchedEffect }
        runCatching { withContext(Dispatchers.IO) { renderPages(file, widthPx = 1080) } }
            .onSuccess { pages = it }
            .onFailure { failed = true }
    }

    Screen(
        onBack = { app.route = Route.NEXT },
        bottom = {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                SecondaryButton("저장·공유", Modifier.weight(1.2f), enabled = file != null) {
                    file?.let { shareReport(context, it) }
                }
                PrimaryButton("다음에 할 일 보기", Modifier.weight(1.6f), icon = R.drawable.ic_chevron_right) { app.route = Route.NEXT }
            }
        },
    ) {
        Title("경찰 제출용 문서")
        Lead("이 문서를 경찰 온라인 신고에 첨부하거나, 경찰서에 가져가세요.")
        val shown = pages
        when {
            failed -> Banner("문서를 열지 못했어요. [저장·공유]로 다른 앱에서 열어 보세요.", BannerKind.ERROR)
            shown == null -> Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Brand.Teal600)
            }
            else -> shown.forEachIndexed { i, page ->
                Image(
                    bitmap = page.asImageBitmap(),
                    contentDescription = "문서 ${i + 1}쪽",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(page.width.toFloat() / page.height)
                        .background(androidx.compose.ui.graphics.Color.White)
                        .border(1.dp, Brand.Line),
                )
            }
        }
    }
}

/** PDF 의 모든 쪽을 흰 바탕 그림으로 그린다. */
private fun renderPages(file: File, widthPx: Int): List<Bitmap> =
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { pdf ->
            (0 until pdf.pageCount).map { i ->
                pdf.openPage(i).use { page ->
                    val h = (widthPx.toFloat() * page.height / page.width).toInt()
                    Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888).also { bmp ->
                        bmp.eraseColor(AColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
        }
    }
