@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.linearcut

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.linearcut.solver.Plan
import com.example.linearcut.solver.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class RenderedPage(val bitmap: android.graphics.Bitmap, val page: Int, val pages: Int)

@Composable internal fun PdfPreview(p: Project, plan: Plan, letter: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var index by remember(letter) { mutableIntStateOf(0) }
    val result by produceState<kotlin.Result<RenderedPage>?>(
        null,
        p.id,
        p.revision,
        plan.mode,
        plan.objective,
        letter,
        index
    ) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching {
                val file = java.io.File.createTempFile("cut-preview-", ".pdf", context.cacheDir)
                try {
                    file.outputStream().use { Reports.pdf(context, p, plan, it, letter) }
                    val descriptor = android.os.ParcelFileDescriptor.open(
                        file,
                        android.os.ParcelFileDescriptor.MODE_READ_ONLY
                    )
                    val renderer = try {
                        android.graphics.pdf.PdfRenderer(descriptor)
                    } catch (
                        e: Exception
                    ) {
                        descriptor.close()
                        throw e
                    }
                    renderer.use { r ->
                        val pageIndex = index.coerceIn(0, r.pageCount - 1)
                        r.openPage(pageIndex).use { page ->
                            val bitmap = android.graphics.Bitmap.createBitmap(
                                page.width,
                                page.height,
                                android.graphics.Bitmap.Config.ARGB_8888
                            )
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            page.render(
                                bitmap,
                                null,
                                null,
                                android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                            )
                            RenderedPage(bitmap, pageIndex, r.pageCount)
                        }
                    }
                } finally {
                    file.delete()
                }
            }
        }
    }
    val page = result?.getOrNull()
    when {
        page != null -> {
            Image(
                page.bitmap.asImageBitmap(),
                contentDescription = stringResource(
                    R.string.ui_pdf_page_description,
                    page.page + 1,
                    page.pages
                ),
                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)
            )
            FlowRow {
                TextButton(enabled = page.page > 0, onClick = {
                    index = page.page - 1
                }) { Text(stringResource(R.string.ui_previous_page)) }
                Text("${page.page + 1}/${page.pages}")
                TextButton(enabled = page.page + 1 < page.pages, onClick = {
                    index = page.page + 1
                }) { Text(stringResource(R.string.ui_next_page)) }
            }
        }

        result == null -> LinearProgressIndicator(Modifier.fillMaxWidth())

        else -> Text(
            stringResource(R.string.ui_preview_unavailable, result?.exceptionOrNull()?.message.orEmpty()),
            color = MaterialTheme.colorScheme.error
        )
    }
}
