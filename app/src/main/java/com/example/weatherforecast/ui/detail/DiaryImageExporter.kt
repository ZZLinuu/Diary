package com.example.weatherforecast.ui.detail

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.ContextCompat
import com.example.weatherforecast.data.local.DiaryEntity
import com.example.weatherforecast.model.ImageSource
import com.example.weatherforecast.util.DateFormatter
import com.example.weatherforecast.util.ImageReader
import com.example.weatherforecast.util.WeatherIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max
import kotlin.math.min

/**
 * 单篇日记导出为 PNG，写入系统相册（minSdk 29 起 MediaStore 免权限）。
 *
 * 为什么用 Canvas 而不是截屏 Compose：导出图需要固定 1080 宽度、可限高、
 * 且不依赖页面当前是否在屏幕上；直接排版绘制更可控，也不会随屏幕密度变形。
 */
class DiaryImageExporter(private val context: Context) {

    suspend fun export(diary: DiaryEntity): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = render(diary)
            try {
                saveToGallery(bitmap, diary)
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun render(diary: DiaryEntity): Bitmap {
        val width = CANVAS_WIDTH
        val padding = PADDING
        val contentWidth = width - (padding * 2).toInt()

        val datePaint = textPaint(36f, COLOR_MUTED)
        val weatherPaint = textPaint(30f, COLOR_SLATE)
        val bodyPaint = textPaint(40f, COLOR_BODY)

        val bodyLayout = diary.content
            .takeIf { it.isNotBlank() }
            ?.let { staticLayout(it, bodyPaint, contentWidth) }
        val weatherText = diary.usableWeather?.let { weather ->
            listOf(weather.temperature.orEmpty(), weather.weatherText.orEmpty())
                .filter { it.isNotBlank() }
                .joinToString(" ")
        }
        val weatherIconWidth = if (weatherText != null) ICON_SIZE + 12f else 0f
        val weatherLayout = weatherText?.let {
            staticLayout(it, weatherPaint, (contentWidth - weatherIconWidth).toInt())
        }

        val photo = loadImage(diary)
        val imageHeight = when {
            photo != null -> min(
                contentWidth.toFloat(),
                photo.height.toFloat() * contentWidth / photo.width
            ).coerceAtLeast(MIN_IMAGE_HEIGHT)

            diary.imageUri != null -> PLACEHOLDER_HEIGHT
            else -> 0f
        }

        var height = padding
        height += datePaint.textSize + 20f
        if (weatherLayout != null) height += weatherLayout.height + 20f
        if (bodyLayout != null) height += 24f + bodyLayout.height
        if (imageHeight > 0f) height += 40f + imageHeight
        height += padding
        // 不允许静默截断：内容/换行过多时明确失败，由上层提示用户
        check(height <= MAX_HEIGHT) { "内容过长，无法导出" }
        val safeHeight = height.toInt()

        val bitmap = Bitmap.createBitmap(width, safeHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        var y = padding
        canvas.drawText(DateFormatter.formatFull(diary.diaryDate), padding, y + datePaint.textSize, datePaint)
        y += datePaint.textSize + 24f

        if (weatherLayout != null) {
            val icon = diary.usableWeather?.let {
                ContextCompat.getDrawable(context, WeatherIcons.iconRes(it.weatherIcon))
            }
            icon?.let { drawable ->
                drawable.setTint(COLOR_SLATE)
                drawable.setBounds(0, 0, ICON_SIZE.toInt(), ICON_SIZE.toInt())
                canvas.save()
                canvas.translate(padding, y)
                drawable.draw(canvas)
                canvas.restore()
            }
            canvas.save()
            canvas.translate(padding + weatherIconWidth, y)
            weatherLayout.draw(canvas)
            canvas.restore()
            y += weatherLayout.height + 16f
        }

        if (bodyLayout != null) {
            y += 24f
            canvas.save()
            canvas.translate(padding, y)
            bodyLayout.draw(canvas)
            canvas.restore()
            y += bodyLayout.height
        }

        if (imageHeight > 0f) {
            y += 40f
            val frame = RectF(padding, y, (width - padding).toFloat(), y + imageHeight)
            if (photo != null) {
                drawPhoto(canvas, photo, frame)
            } else {
                drawPlaceholder(canvas, frame, weatherPaint)
            }
        }

        return bitmap
    }

    /** 中心裁剪铺满图片框，避免拉伸变形 */
    private fun drawPhoto(canvas: Canvas, photo: Bitmap, frame: RectF) {
        val path = Path().apply { addRoundRect(frame, 24f, 24f, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(path)
        val scale = max(frame.width() / photo.width, frame.height() / photo.height)
        val offsetX = frame.left + (frame.width() - photo.width * scale) / 2f
        val offsetY = frame.top + (frame.height() - photo.height * scale) / 2f
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(offsetX, offsetY)
        }
        canvas.drawBitmap(
            photo,
            matrix,
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        )
        canvas.restore()
    }

    /** 网络图下载失败时画占位块，导出流程不中断 */
    private fun drawPlaceholder(canvas: Canvas, frame: RectF, paint: TextPaint) {
        val placeholder = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E7EBF0") }
        canvas.drawRoundRect(frame, 24f, 24f, placeholder)
        val text = "图片未获取"
        val textWidth = paint.measureText(text)
        canvas.drawText(
            text,
            frame.centerX() - textWidth / 2f,
            frame.centerY() + paint.textSize / 3f,
            paint
        )
    }

    private fun loadImage(diary: DiaryEntity): Bitmap? = when {
        diary.imageUri.isNullOrBlank() -> null
        diary.imageSource == ImageSource.LOCAL ->
            ImageReader.decodeFile(diary.imageUri, TARGET_LONG_EDGE)

        diary.imageSource == ImageSource.REMOTE -> download(diary.imageUri)
        else -> null
    }

    private fun download(url: String): Bitmap? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                instanceFollowRedirects = true
            }
            if (connection.responseCode !in 200..299) return null
            val bytes = connection.inputStream.use { ImageReader.readLimited(it) }
                ?: return null
            ImageReader.decodeBytes(bytes, TARGET_LONG_EDGE)
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun saveToGallery(bitmap: Bitmap, diary: DiaryEntity): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "diary_${diary.id}_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/日记本")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("无法写入相册")
        try {
            resolver.openOutputStream(uri)?.use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            } ?: error("无法写入相册")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return uri
    }

    private fun staticLayout(text: String, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(8f, 1.2f)
            .setIncludePad(false)
            .build()

    private fun textPaint(size: Float, color: Int, bold: Boolean = false): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = if (bold) {
                Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            } else {
                Typeface.DEFAULT
            }
        }

    private companion object {
        const val CANVAS_WIDTH = 1080
        const val TARGET_LONG_EDGE = CANVAS_WIDTH * 2
        const val PADDING = 64f
        const val ICON_SIZE = 40f
        const val MIN_IMAGE_HEIGHT = 360f
        const val PLACEHOLDER_HEIGHT = 240f
        const val MAX_HEIGHT = 8_000f

        val COLOR_INK = Color.parseColor("#1B1F24")
        val COLOR_BODY = Color.parseColor("#33383F")
        val COLOR_MUTED = Color.parseColor("#6B7280")
        val COLOR_SLATE = Color.parseColor("#4E6B8A")
    }
}
