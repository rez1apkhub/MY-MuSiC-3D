package com.mymusic3d.data

import android.content.Context
import android.graphics.*
import android.media.ExifInterface
import android.net.Uri
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.util.Random
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Builds the blue "3D hologram" artwork from any portrait photo.
 * The person is found on-device with ML Kit (bundled model, no internet needed),
 * tinted into a hologram and placed on a generated cylinder + pedestal design.
 */
object HoloMaker {
    private const val W = 1024

    private class Mask(val w: Int, val h: Int, val a: FloatArray)

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }.addOnFailureListener { c.resumeWithException(it) }
    }

    suspend fun loadBitmap(ctx: Context, uri: Uri, maxSide: Int): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0) return@withContext null
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            var bmp: Bitmap = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return@withContext null
            val orientation = try {
                ctx.contentResolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                } ?: 1
            } catch (_: Exception) { 1 }
            val deg = when (orientation) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
            if (deg != 0f) {
                val m = Matrix().apply { postRotate(deg) }
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
            val s = maxSide.toFloat() / max(bmp.width, bmp.height)
            if (s < 1f) bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true)
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    /** Use an already-made hologram image as is (centre-cropped to a square). */
    fun squareFit(src: Bitmap): Bitmap {
        val d = min(src.width, src.height)
        val c = Bitmap.createBitmap(src, (src.width - d) / 2, (src.height - d) / 2, d, d)
        return Bitmap.createScaledBitmap(c, W, W, true)
    }

    private suspend fun segment(src: Bitmap): Mask? {
        val opts = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .enableRawSizeMask()
            .build()
        val seg = Segmentation.getClient(opts)
        return try {
            val m = seg.process(InputImage.fromBitmap(src, 0)).await()
            val buf = m.buffer
            buf.rewind()
            val arr = FloatArray(m.width * m.height)
            for (i in arr.indices) arr[i] = buf.getFloat()
            Mask(m.width, m.height, arr)
        } catch (_: Throwable) {
            null
        } finally {
            seg.close()
        }
    }

    /** Returns null when no person could be found. */
    suspend fun make(src: Bitmap, plateName: String): Bitmap? {
        val mask = segment(src) ?: return null
        return withContext(Dispatchers.Default) { compose(src, mask, plateName) }
    }

    private fun smooth(x: Float): Float {
        val t = ((x - 0.35f) / 0.3f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun compose(src0: Bitmap, mask: Mask, plateName: String): Bitmap? {
        val src = if (src0.width == mask.w && src0.height == mask.h) src0 else Bitmap.createScaledBitmap(src0, mask.w, mask.h, true)
        var x0 = mask.w; var x1 = -1; var y0 = mask.h; var y1 = -1; var count = 0
        for (y in 0 until mask.h) for (x in 0 until mask.w) {
            if (mask.a[y * mask.w + x] > 0.5f) {
                count++
                if (x < x0) x0 = x
                if (x > x1) x1 = x
                if (y < y0) y0 = y
                if (y > y1) y1 = y
            }
        }
        if (x1 < 0 || count < mask.w * mask.h * 0.02f) return null
        val bw = x1 - x0 + 1
        val bh = y1 - y0 + 1

        // ---- hologram-tinted person (ARGB) + alpha-only copy for the glow ----
        val all = IntArray(mask.w * mask.h)
        src.getPixels(all, 0, mask.w, 0, 0, mask.w, mask.h)
        val px = IntArray(bw * bh)
        val alpha = ByteArray(bw * bh)
        for (y in 0 until bh) for (x in 0 until bw) {
            val i = y * bw + x
            val gi = (y0 + y) * mask.w + (x0 + x)
            val a = smooth(mask.a[gi])
            val fade = ((bh - 1 - y) / (bh * 0.16f)).coerceIn(0f, 1f)
            val col = all[gi]
            val r = Color.red(col); val g = Color.green(col); val b = Color.blue(col)
            val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            val t = lum.pow(0.8f)
            val rr = (10f + 110f * t) * 0.8f + r * 0.2f
            val gg = (45f + 160f * t) * 0.8f + g * 0.2f
            val bb = (120f + 135f * t) * 0.8f + b * 0.2f
            val sl = if (y % 4 == 0) 0.78f else 1.12f
            val al = (a * fade * 255f).toInt().coerceIn(0, 255)
            px[i] = Color.argb(al, (rr * sl).toInt().coerceIn(0, 255), (gg * sl).toInt().coerceIn(0, 255), (bb * sl).toInt().coerceIn(0, 255))
            alpha[i] = al.toByte()
        }
        val personBmp = Bitmap.createBitmap(px, bw, bh, Bitmap.Config.ARGB_8888)
        val alphaBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ALPHA_8)
        alphaBmp.copyPixelsFromBuffer(ByteBuffer.wrap(alpha))

        // ---- background artwork ----
        val out = Bitmap.createBitmap(W, W, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val wf = W.toFloat()
        p.shader = LinearGradient(0f, 0f, 0f, wf, intArrayOf(Color.rgb(2, 6, 24), Color.rgb(3, 16, 52), Color.rgb(2, 8, 30)), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, wf, wf, p)
        p.shader = RadialGradient(512f, 880f, 520f, Color.argb(120, 0, 150, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, wf, wf, p)
        p.shader = null

        // blurred side lights
        p.maskFilter = BlurMaskFilter(26f, BlurMaskFilter.Blur.NORMAL)
        val rnd = Random(7)
        for (i in 0 until 6) {
            p.color = Color.argb(110 + rnd.nextInt(60), 40, 110 + rnd.nextInt(80), 255)
            val top = 140f + i * 110f
            c.drawRoundRect(RectF(30f, top, 100f, top + 60f), 12f, 12f, p)
            p.color = Color.argb(90 + rnd.nextInt(60), 120 + rnd.nextInt(100), 120, 255)
            c.drawRoundRect(RectF(924f, top + 20f, 994f, top + 80f), 12f, 12f, p)
        }
        p.maskFilter = null

        // glowing cylinder
        val cl = 130f; val cr = 894f; val ct = 110f; val cb = 880f
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, ct, 0f, cb, Color.argb(35, 40, 140, 255), Color.argb(110, 40, 170, 255), Shader.TileMode.CLAMP)
        c.drawRect(cl, ct, cr, cb, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1f
        p.color = Color.argb(40, 120, 200, 255)
        var gy = ct
        while (gy < cb) { c.drawLine(cl, gy, cr, gy, p); gy += 18f }
        var gx = cl
        while (gx < cr) { c.drawLine(gx, ct, gx, cb, p); gx += 24f }
        p.strokeWidth = 3f
        p.color = Color.argb(220, 120, 210, 255)
        c.drawLine(cl, ct, cl, cb, p)
        c.drawLine(cr, ct, cr, cb, p)
        c.drawOval(RectF(cl, ct - 40f, cr, ct + 40f), p)
        c.drawOval(RectF(cl, cb - 40f, cr, cb + 40f), p)
        p.style = Paint.Style.FILL
        for (i in 0 until 120) {
            p.color = Color.argb(60 + rnd.nextInt(160), 140, 220, 255)
            c.drawCircle(cl + rnd.nextFloat() * (cr - cl), ct + rnd.nextFloat() * (cb - ct), 1f + rnd.nextFloat() * 2f, p)
        }

        // orbit rings behind the person
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        p.color = Color.argb(210, 40, 160, 255)
        p.maskFilter = BlurMaskFilter(6f, BlurMaskFilter.Blur.NORMAL)
        c.drawOval(RectF(60f, 690f, 964f, 770f), p)
        c.drawOval(RectF(50f, 780f, 974f, 860f), p)
        p.maskFilter = null

        // ---- person with neon rim ----
        val sc = min(700f / bw, 760f / bh)
        val dx = (wf - bw * sc) / 2f
        val dy = 905f - bh * sc
        c.save()
        c.translate(dx, dy)
        c.scale(sc, sc)
        val gp = Paint(Paint.ANTI_ALIAS_FLAG)
        gp.color = Color.argb(230, 70, 200, 255)
        gp.maskFilter = BlurMaskFilter(30f, BlurMaskFilter.Blur.NORMAL)
        c.drawBitmap(alphaBmp, 0f, 0f, gp)
        gp.maskFilter = BlurMaskFilter(8f, BlurMaskFilter.Blur.NORMAL)
        c.drawBitmap(alphaBmp, 0f, 0f, gp)
        c.drawBitmap(personBmp, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        c.restore()

        // ---- pedestal ----
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 900f, 0f, 1010f, Color.rgb(50, 70, 100), Color.rgb(8, 14, 30), Shader.TileMode.CLAMP)
        c.drawOval(RectF(70f, 900f, 954f, 1010f), p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 5f
        p.color = Color.rgb(60, 190, 255)
        p.maskFilter = BlurMaskFilter(8f, BlurMaskFilter.Blur.NORMAL)
        c.drawOval(RectF(70f, 900f, 954f, 1010f), p)
        p.strokeWidth = 3f
        c.drawOval(RectF(190f, 910f, 834f, 985f), p)
        p.maskFilter = null
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(512f, 935f, 260f, Color.argb(255, 200, 240, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawOval(RectF(240f, 905f, 784f, 965f), p)
        p.shader = null

        // ---- name plate ----
        p.color = Color.argb(235, 5, 12, 30)
        c.drawRoundRect(RectF(300f, 945f, 724f, 1010f), 18f, 18f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.5f
        p.color = Color.rgb(60, 190, 255)
        c.drawRoundRect(RectF(300f, 945f, 724f, 1010f), 18f, 18f, p)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG)
        tp.textAlign = Paint.Align.CENTER
        tp.typeface = Typeface.DEFAULT_BOLD
        tp.color = Color.rgb(70, 210, 255)
        tp.textSize = 28f
        c.drawText("3D HOLOGRAM", 512f, 975f, tp)
        tp.typeface = Typeface.DEFAULT
        tp.color = Color.WHITE
        tp.textSize = 24f
        c.drawText(plateName, 512f, 1000f, tp)
        return out
    }
}
