package com.example.weatherforecast.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * 图片读取、限额与解码边界的统一入口。
 * 只处理字节与 Bitmap，不负责文件命名、目录管理或相册写入。
 */
object ImageReader {

    /** 有界复制：超过 limit 立即返回 false，不把剩余内容读完。 */
    fun copyLimited(
        source: InputStream,
        dest: OutputStream,
        limit: Int = ImageLimits.MAX_BYTES
    ): Boolean {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val read = source.read(buffer)
            if (read < 0) return true
            total += read
            if (total > limit) return false
            dest.write(buffer, 0, read)
        }
    }

    /** 有界读取：超过上限立即放弃，绝不给调用方返回超限字节。 */
    fun readLimited(
        input: InputStream,
        limit: Int = ImageLimits.MAX_BYTES
    ): ByteArray? {
        val output = ByteArrayOutputStream()
        return if (copyLimited(input, output, limit)) output.toByteArray() else null
    }

    /** 文件格式可解码，且宽高与像素数在安全范围内。 */
    fun isDecodableWithinLimits(file: File): Boolean {
        val bounds = boundsOfFile(file.absolutePath)
        return isSafeBounds(bounds.outWidth, bounds.outHeight)
    }

    /** 内存字节可解码，且宽高与像素数在安全范围内。 */
    fun isDecodableWithinLimits(bytes: ByteArray): Boolean {
        val bounds = boundsOfBytes(bytes)
        return isSafeBounds(bounds.outWidth, bounds.outHeight)
    }

    /** 本地文件：校验边界后按长边采样解码，失败返回 null。 */
    fun decodeFile(path: String, targetLongEdge: Int): Bitmap? = try {
        val bounds = boundsOfFile(path)
        if (!isSafeBounds(bounds.outWidth, bounds.outHeight)) {
            null
        } else {
            BitmapFactory.decodeFile(
                path,
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize(
                        bounds.outWidth,
                        bounds.outHeight,
                        targetLongEdge
                    )
                }
            )
        }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    /** 内存字节：校验边界后按长边采样解码，失败返回 null。 */
    fun decodeBytes(bytes: ByteArray, targetLongEdge: Int): Bitmap? = try {
        val bounds = boundsOfBytes(bytes)
        if (!isSafeBounds(bounds.outWidth, bounds.outHeight)) {
            null
        } else {
            BitmapFactory.decodeByteArray(
                bytes,
                0,
                bytes.size,
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize(
                        bounds.outWidth,
                        bounds.outHeight,
                        targetLongEdge
                    )
                }
            )
        }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    fun isSafeBounds(width: Int, height: Int): Boolean =
        width > 0 && height > 0 &&
            width.toLong() * height.toLong() <= ImageLimits.MAX_PIXELS

    /**
     * 按长边降采样，防止极端长图/细长图因短边不超限
     * 而按原尺寸解码导致 OOM。
     */
    fun sampleSize(sourceWidth: Int, sourceHeight: Int, targetLongEdge: Int): Int {
        var sample = 1
        while (sourceWidth / sample > targetLongEdge ||
            sourceHeight / sample > targetLongEdge
        ) {
            sample *= 2
        }
        return sample
    }

    private fun boundsOfFile(path: String): BitmapFactory.Options =
        BitmapFactory.Options().apply { inJustDecodeBounds = true }.also {
            BitmapFactory.decodeFile(path, it)
        }

    private fun boundsOfBytes(bytes: ByteArray): BitmapFactory.Options =
        BitmapFactory.Options().apply { inJustDecodeBounds = true }.also {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, it)
        }
}
