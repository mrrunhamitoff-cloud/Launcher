package ru.rinat.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream

/** Библиотека картинок фона: копии хранятся внутри приложения (уменьшенные до ~2400 px). */
object Wallpapers {
    private var counter = 0

    private fun dir(ctx: Context): File {
        val d = File(ctx.filesDir, "wallpapers")
        if (!d.exists()) d.mkdirs()
        return d
    }

    fun list(ctx: Context): List<File> {
        val files = dir(ctx).listFiles() ?: return emptyList()
        return files.filter { it.isFile && it.name.endsWith(".jpg") }.sortedBy { it.name }
    }

    fun isImage(f: File): Boolean {
        val n = f.name.lowercase()
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") ||
            n.endsWith(".webp") || n.endsWith(".bmp")
    }

    fun importUri(ctx: Context, uri: Uri): Boolean {
        return try {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null) false else process(ctx, bytes)
        } catch (e: Throwable) {
            false
        }
    }

    fun importFile(ctx: Context, f: File): Boolean {
        return try {
            process(ctx, f.readBytes())
        } catch (e: Throwable) {
            false
        }
    }

    @Synchronized
    private fun process(ctx: Context, bytes: ByteArray): Boolean {
        val o = BitmapFactory.Options()
        o.inJustDecodeBounds = true
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return false
        var s = 1
        while (o.outWidth / s > 2400 || o.outHeight / s > 2400) s *= 2
        val o2 = BitmapFactory.Options()
        o2.inSampleSize = s
        var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o2) ?: return false

        val rot: Float = try {
            val orient = ExifInterface(ByteArrayInputStream(bytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
            when (orient) {
                6 -> 90f
                3 -> 180f
                8 -> 270f
                else -> 0f
            }
        } catch (e: Exception) {
            0f
        }
        if (rot != 0f) {
            val m = Matrix()
            m.postRotate(rot)
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }

        counter++
        val f = File(dir(ctx), "wp_" + System.currentTimeMillis() + "_" + counter + ".jpg")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return true
    }

    /** Декодирование для показа на весь экран. */
    fun decode(f: File, reqW: Int, reqH: Int): Bitmap? {
        return try {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeFile(f.absolutePath, o)
            var s = 1
            while (o.outWidth / (s * 2) >= reqW && o.outHeight / (s * 2) >= reqH) s *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = s
            BitmapFactory.decodeFile(f.absolutePath, o2)
        } catch (e: Throwable) {
            null
        }
    }

    fun thumb(f: File, targetW: Int): Bitmap? {
        return try {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeFile(f.absolutePath, o)
            var s = 1
            while (o.outWidth / (s * 2) >= targetW) s *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = s
            BitmapFactory.decodeFile(f.absolutePath, o2)
        } catch (e: Throwable) {
            null
        }
    }
}
