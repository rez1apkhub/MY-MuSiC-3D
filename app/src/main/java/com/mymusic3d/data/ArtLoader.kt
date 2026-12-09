package com.mymusic3d.data

import android.content.Context
import android.graphics.*
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min

object ArtLoader {
    private const val S = 384
    private val cache = LruCache<Long, Bitmap>(32)
    private val placeholders = HashMap<String, Bitmap>()

    suspend fun load(ctx: Context, song: Song): Bitmap = withContext(Dispatchers.IO) {
        cache.get(song.id) ?: run {
            var bmp: Bitmap? = null
            try {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(ctx, song.uri)
                    val pic = r.embeddedPicture
                    if (pic != null) bmp = BitmapFactory.decodeByteArray(pic, 0, pic.size)
                } finally {
                    r.release()
                }
            } catch (_: Throwable) {
            }
            if (bmp == null && Build.VERSION.SDK_INT >= 29) {
                try {
                    bmp = ctx.contentResolver.loadThumbnail(song.uri, Size(S, S), null)
                } catch (_: Throwable) {
                }
            }
            val out = bmp?.let { square(it) } ?: generated(song.title + song.album)
            cache.put(song.id, out)
            out
        }
    }

    @Synchronized
    fun placeholder(seed: String): Bitmap = placeholders.getOrPut(seed) { generated(seed) }

    private fun square(b: Bitmap): Bitmap {
        val d = min(b.width, b.height)
        val c = Bitmap.createBitmap(b, (b.width - d) / 2, (b.height - d) / 2, d, d)
        val s = if (d > S) Bitmap.createScaledBitmap(c, S, S, true) else c
        return s.copy(Bitmap.Config.ARGB_8888, false) ?: s
    }

    private fun generated(seed: String): Bitmap {
        val bmp = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val hue = (abs(seed.hashCode()) % 360).toFloat()
        val c1 = Color.HSVToColor(floatArrayOf(hue, 0.75f, 0.85f))
        val c2 = Color.HSVToColor(floatArrayOf((hue + 70f) % 360f, 0.8f, 0.35f))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, S.toFloat(), S.toFloat(), c1, c2, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, S.toFloat(), S.toFloat(), p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 6f
        p.color = Color.argb(70, 255, 255, 255)
        for (i in 1..4) c.drawCircle(S * 0.5f, S * 0.5f, S * 0.09f * i + 20f, p)
        p.style = Paint.Style.FILL
        p.color = Color.WHITE
        p.textSize = S * 0.34f
        p.typeface = Typeface.DEFAULT_BOLD
        p.textAlign = Paint.Align.CENTER
        c.drawText("♪", S / 2f, S / 2f + S * 0.12f, p)
        return bmp
    }

    /** Vivid accent colour derived from the artwork. */
    fun dominant(b: Bitmap): Int {
        val s = Bitmap.createScaledBitmap(b, 16, 16, true)
        var r = 0L; var g = 0L; var bl = 0L
        for (x in 0 until 16) for (y in 0 until 16) {
            val px = s.getPixel(x, y)
            r += Color.red(px); g += Color.green(px); bl += Color.blue(px)
        }
        val hsv = FloatArray(3)
        Color.RGBToHSV((r / 256).toInt(), (g / 256).toInt(), (bl / 256).toInt(), hsv)
        hsv[1] = hsv[1].coerceAtLeast(0.55f)
        hsv[2] = hsv[2].coerceAtLeast(0.85f)
        return Color.HSVToColor(hsv)
    }
}
