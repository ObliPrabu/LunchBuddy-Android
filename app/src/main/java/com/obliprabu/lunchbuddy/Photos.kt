package com.obliprabu.lunchbuddy

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File

/**
 * One photo per dish, kept on this device only (not synced, so it can't fill up
 * anyone's online storage). Deleted along with everything else by "Delete my data".
 */
object Photos {
    private fun folder(context: Context) = File(context.filesDir, "photos").apply { mkdirs() }

    fun file(context: Context, dish: String) = File(folder(context), "${dish.hashCode().toUInt()}.jpg")

    /** Where the camera should write, and the address to give it. */
    fun cameraTarget(context: Context): Pair<File, Uri> {
        val shot = File(File(context.cacheDir, "shots").apply { mkdirs() }, "new.jpg")
        return shot to FileProvider.getUriForFile(context, "com.obliprabu.lunchbuddy.photos", shot)
    }

    /** Saves a picture from a file, turned upright and shrunk so it stays small. */
    fun save(context: Context, dish: String, source: File) {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(source.path, it) }
        var shrink = 1
        while (size.outWidth / shrink > 1800) shrink *= 2
        val raw = BitmapFactory.decodeFile(source.path, BitmapFactory.Options().apply { inSampleSize = shrink }) ?: return
        val turn = when (ExifInterface(source.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(turn) }, true)
        val scale = 900f / maxOf(upright.width, upright.height)
        val small = if (scale < 1) Bitmap.createScaledBitmap(upright, (upright.width * scale).toInt(), (upright.height * scale).toInt(), true) else upright
        file(context, dish).outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    fun load(context: Context, dish: String): Bitmap? =
        file(context, dish).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    fun deleteAll(context: Context) {
        folder(context).listFiles()?.forEach { it.delete() }
    }
}
