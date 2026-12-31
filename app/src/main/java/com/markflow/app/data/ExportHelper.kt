package com.markflow.app.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.FileProvider
import com.markflow.app.domain.engine.AnnotationUiState
import com.markflow.app.ui.canvas.drawCanvasElement
import com.markflow.app.ui.canvas.drawStudioBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExportResult(
    val galleryUri: Uri?,
    val shareUri: Uri?
)

object ExportHelper {

    suspend fun decodeSampledBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int = 2048
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            var inSampleSize = 1
            while (bounds.outWidth / inSampleSize > maxDimension || bounds.outHeight / inSampleSize > maxDimension) {
                inSampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                this.inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)?.asImageBitmap()
            }
        }.getOrNull()
    }

    suspend fun exportCanvasSnapshot(
        context: Context,
        state: AnnotationUiState,
        backdropBitmap: ImageBitmap?,
        canvasSize: Size,
        density: Float
    ): ExportResult = withContext(Dispatchers.IO) {
        val widthPx = canvasSize.width.toInt().coerceIn(720, 4096)
        val heightPx = canvasSize.height.toInt().coerceIn(720, 4096)
        val bitmap = renderSnapshotBitmap(
            state = state,
            backdropBitmap = backdropBitmap,
            widthPx = widthPx,
            heightPx = heightPx,
            density = density
        )

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "MarkFlow_$timestamp.png"

        val galleryUri = saveToGallery(context, bitmap, fileName)
        val shareUri = saveForSharing(context, bitmap, fileName)
        ExportResult(galleryUri = galleryUri, shareUri = shareUri)
    }

    private fun renderSnapshotBitmap(
        state: AnnotationUiState,
        backdropBitmap: ImageBitmap?,
        widthPx: Int,
        heightPx: Int,
        density: Float
    ): Bitmap {
        val imageBitmap = ImageBitmap(widthPx, heightPx)
        val drawScope = CanvasDrawScope()
        drawScope.draw(
            density = Density(density),
            layoutDirection = LayoutDirection.Ltr,
            canvas = Canvas(imageBitmap),
            size = Size(widthPx.toFloat(), heightPx.toFloat())
        ) {
            drawStudioBackground(state.background, backdropBitmap)
            for (element in state.elements) {
                drawCanvasElement(element)
            }
        }
        return imageBitmap.asAndroidBitmap()
    }

    private fun saveToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String
    ): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MarkFlow")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
            }
            uri
        }.getOrElse {
            resolver.delete(uri, null, null)
            null
        }
    }

    private fun saveForSharing(
        context: Context,
        bitmap: Bitmap,
        fileName: String
    ): Uri? {
        return runCatching {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }

    fun launchShareIntent(context: Context, shareUri: Uri) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享批注图片"))
    }
}
