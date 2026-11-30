package com.codewall
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File

/** Безопасный импорт картинок из галереи: доступ только к выбранному файлу, размер ограничен, поворот по EXIF. */
object ImageStore {
    private fun dir(ctx: Context): File { val d = File(ctx.filesDir, "images"); d.mkdirs(); return d }

    fun save(ctx: Context, uri: Uri): String {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth <= 0 || o.outHeight <= 0) throw ModelException("Не удалось прочитать изображение.")
        var s = 1
        while (o.outWidth / s > 1280 || o.outHeight / s > 1280) s *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = s }
        var bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw ModelException("Не удалось открыть изображение.")
        val orient = try {
            ctx.contentResolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) } ?: 1
        } catch (e: Exception) { 1 }
        val deg = when (orient) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
        if (deg != 0f) {
            val m = Matrix(); m.postRotate(deg)
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        val fn = "i" + System.currentTimeMillis() + ".jpg"
        File(dir(ctx), fn).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bmp.recycle()
        return fn
    }

    fun load(ctx: Context, name: String): Bitmap? = try {
        BitmapFactory.decodeFile(File(dir(ctx), File(name).name).path)
    } catch (e: Throwable) { null }
}
