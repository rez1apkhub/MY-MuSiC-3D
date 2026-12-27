package com.mymusic3d.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mymusic3d.data.ArtLoader
import com.mymusic3d.data.Song
import kotlin.math.roundToInt

fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

/**
 * Cached prismatic glass: translucent tinted body, soft edge lighting,
 * a diagonal specular wash and a fine inner bevel. No expensive background blur.
 */
@Composable
fun Modifier.holoSurface(
    corner: Dp = 24.dp,
    tint: Color? = null,
    lift: Dp = 6.dp,
    strength: Float = 1f
): Modifier {
    val a1 = tint ?: LocalAccent.current
    val a2 = LocalAccent2.current
    val power = strength.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(corner)
    val lifted = if (lift > 0.dp) this.shadow(lift + 2.dp, shape,
        ambientColor = a1.copy(0.40f), spotColor = Color.Black.copy(0.62f)) else this
    return lifted.clip(shape)
        .background(Brush.linearGradient(listOf(
            lerp(HoloColors.Ink, a1, 0.27f * power).copy(0.82f * power),
            a1.copy(0.13f * power),
            a2.copy(0.23f * power),
            HoloColors.Ink.copy(0.64f * power)
        )))
        .drawWithCache {
            val inner = 2.dp.toPx()
            val r = (corner.toPx() - inner).coerceAtLeast(0f)
            val innerSize = Size((size.width - inner * 2).coerceAtLeast(0f), (size.height - inner * 2).coerceAtLeast(0f))
            val gloss = Brush.linearGradient(
                0f to Color.White.copy(0.23f * power),
                0.22f to Color.White.copy(0.055f * power),
                0.62f to Color.Transparent,
                1f to Color.Transparent,
                start = Offset.Zero, end = Offset(size.width, size.height)
            )
            val bevel = Brush.linearGradient(listOf(
                Color.White.copy(0.30f * power), a1.copy(0.10f * power),
                Color.Transparent, Color.Black.copy(0.26f * power)
            ))
            onDrawWithContent {
                drawRect(gloss)
                drawContent()
                if (innerSize.width > 0f && innerSize.height > 0f) {
                    drawRoundRect(bevel, topLeft = Offset(inner, inner), size = innerSize,
                        cornerRadius = CornerRadius(r, r), style = Stroke(0.7.dp.toPx()))
                }
            }
        }
        .border(1.dp, Brush.linearGradient(listOf(
            lerp(a1, Color.White, 0.42f).copy(0.22f + 0.44f * power),
            a1.copy(0.13f + 0.14f * power),
            a2.copy(0.23f + 0.36f * power)
        )), shape)
}

/** Clearly selected compact control: bright glass face, specular rim and depth. */
@Composable
fun Modifier.selectedHolo(corner: Dp, tint: Color? = null): Modifier {
    val accent = tint ?: LocalAccent.current
    val shape = RoundedCornerShape(corner)
    return shadow(5.dp, shape, ambientColor = accent.copy(0.7f), spotColor = accent.copy(0.56f))
        .clip(shape)
        .background(Brush.verticalGradient(listOf(
            lerp(accent, Color.White, 0.55f), lerp(accent, Color.White, 0.18f),
            lerp(accent, Color.White, 0.10f)
        )))
        .border(1.35.dp, Brush.linearGradient(listOf(Color.White.copy(0.96f), accent, Color.White.copy(0.56f))), shape)
}

/** Selected large panel stays translucent, rather than making the text hard to read. */
@Composable
fun Modifier.selectedPanel(corner: Dp, tint: Color? = null): Modifier {
    val accent = tint ?: LocalAccent.current
    return holoSurface(corner, accent, lift = 2.dp)
        .background(accent.copy(0.20f))
        .border(1.5.dp, lerp(accent, Color.White, 0.36f), RoundedCornerShape(corner))
}

@Composable
fun Glass(
    modifier: Modifier = Modifier, corner: Dp = 24.dp,
    tint: Color? = null, lift: Dp = 6.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier.holoSurface(corner, tint, lift), content = content)
}

/** Static aurora for Library, Settings and Audio Lab; brushes cached by size/theme. */
@Composable
fun HoloBackdrop(modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    val secondary = LocalAccent2.current
    Box(modifier.background(Brush.verticalGradient(listOf(
        Color(0xFF111A32), Color(0xFF111026), Color(0xFF070D1A)
    ))).drawWithCache {
        val radius = size.maxDimension.coerceAtLeast(1f)
        val first = Brush.radialGradient(
            listOf(accent.copy(0.30f), accent.copy(0.09f), Color.Transparent),
            center = Offset(0f, size.height * 0.12f), radius = radius * 0.72f
        )
        val second = Brush.radialGradient(
            listOf(secondary.copy(0.26f), HoloColors.Violet.copy(0.10f), Color.Transparent),
            center = Offset(size.width, size.height * 0.53f), radius = radius * 0.65f
        )
        val third = Brush.radialGradient(
            listOf(HoloColors.Mint.copy(0.19f), Color.Transparent),
            center = Offset(size.width * 0.10f, size.height * 0.98f), radius = radius * 0.45f
        )
        onDrawBehind {
            drawRect(first); drawRect(second); drawRect(third)
        }
    })
}

/** Gradient glowing heading. */
@Composable
fun NeonTitle(text: String, size: TextUnit = 24.sp, modifier: Modifier = Modifier) {
    val a1 = LocalAccent.current
    val a2 = LocalAccent2.current
    Text(
        text, modifier,
        style = TextStyle(
            brush = Brush.linearGradient(listOf(Color.White, a1, a2)),
            fontSize = size, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp,
            shadow = Shadow(a1.copy(0.7f), blurRadius = 18f)
        )
    )
}

/** Cards tilt towards your finger in 3D while pressed. Does not consume touches. */
fun Modifier.tilt3D(amount: Float = 14f): Modifier = composed {
    var rx by remember { mutableFloatStateOf(0f) }
    var ry by remember { mutableFloatStateOf(0f) }
    val ax by animateFloatAsState(rx, spring(dampingRatio = 0.5f, stiffness = 300f), label = "rx")
    val ay by animateFloatAsState(ry, spring(dampingRatio = 0.5f, stiffness = 300f), label = "ry")
    this
        .graphicsLayer { rotationX = ax; rotationY = ay; cameraDistance = 16f * density }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull()
                    if (c != null && c.pressed) {
                        ry = ((c.position.x / size.width) - 0.5f) * amount
                        rx = -((c.position.y / size.height) - 0.5f) * amount
                    } else {
                        rx = 0f; ry = 0f
                    }
                }
            }
        }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val a1 = LocalAccent.current
    Box(
        Modifier
            .then(if (selected) Modifier.selectedHolo(50.dp, a1)
                else Modifier.holoSurface(50.dp, a1, lift = 0.dp, strength = 0.37f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) HoloColors.Ink else Color.White.copy(0.84f))
    }
}

@Composable
fun ArtThumb(song: Song?, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, song?.id) {
        value = if (song == null) null else ArtLoader.load(ctx, song)
    }
    Box(modifier.background(Color.White.copy(0.08f))) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@Composable
fun Spectrum(data: FloatArray, modifier: Modifier = Modifier, color: Color) {
    val a2 = LocalAccent2.current
    Canvas(modifier) {
        val n = data.size
        val gap = 3.dp.toPx()
        val w = (size.width - gap * (n - 1)) / n
        for (i in 0 until n) {
            val h = (data[i].coerceIn(0f, 1f) * size.height).coerceAtLeast(4.dp.toPx())
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(a2, color.copy(alpha = 0.25f)), startY = size.height - h, endY = size.height),
                topLeft = Offset(i * (w + gap), size.height - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2)
            )
        }
    }
}

/** 3D play/pause button with glowing pulse, gradient progress ring; tilts & bounces when pressed. */
@Composable
fun PlayButton3D(playing: Boolean, progress: Float, onClick: () -> Unit, size: Dp = 92.dp) {
    val a1 = LocalAccent.current
    val a2 = LocalAccent2.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "s")
    val rot by animateFloatAsState(if (pressed) 22f else 0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "r")
    val glow = if (playing) 0.86f else 0.35f
    Box(
        Modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale; rotationX = rot; cameraDistance = 14f * density }
            .clickable(interactionSource = src, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Brush.radialGradient(listOf(a1.copy(alpha = 0.5f * glow), Color.Transparent)), radius = this.size.minDimension / 2f)
            val st = 5.dp.toPx()
            val tl = Offset(st / 2, st / 2)
            val sz = Size(this.size.width - st, this.size.height - st)
            drawArc(Color.White.copy(0.14f), 0f, 360f, false, tl, sz, style = Stroke(st))
            drawArc(Brush.linearGradient(listOf(a1, a2)), -90f, 360f * progress.coerceIn(0f, 1f), false, tl, sz, style = Stroke(st, cap = StrokeCap.Round))
        }
        Box(
            Modifier
                .padding(10.dp)
                .fillMaxSize()
                .shadow(16.dp, CircleShape, ambientColor = a1, spotColor = a2)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(lerp(a1, Color.White, 0.6f), a1, lerp(a2, Color.Black, 0.4f))))
                .border(1.dp, Color.White.copy(0.6f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(size * 0.42f))
        }
    }
}

@Composable
fun SongRow(song: Song, current: Boolean, fav: Boolean, onClick: () -> Unit, onMore: () -> Unit) {
    val a1 = LocalAccent.current
    val a2 = LocalAccent2.current
    val artShape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(if (current) Modifier.selectedPanel(16.dp, a1) else Modifier.background(Color.White.copy(0.025f)))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtThumb(
            song,
            Modifier.size(50.dp).shadow(2.dp, artShape, ambientColor = a1.copy(0.2f), spotColor = a2.copy(0.2f)).clip(artShape)
                .border(1.dp, Brush.linearGradient(listOf(a1.copy(0.32f), a2.copy(0.22f))), artShape)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (current) FontWeight.Bold else FontWeight.SemiBold, color = if (current) Color.White else Color.White.copy(0.88f))
            Text("${song.artist} • ${fmt(song.duration)}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Color.White.copy(0.6f))
        }
        if (current) Icon(Icons.Rounded.GraphicEq, null, tint = a1, modifier = Modifier.size(20.dp))
        if (fav) Icon(Icons.Rounded.Favorite, null, tint = a2, modifier = Modifier.size(18.dp))
        IconButton(onClick = onMore) { Icon(Icons.Rounded.MoreVert, null, tint = Color.White.copy(0.8f)) }
    }
}

/** Compact "previous / next song" card. */
@Composable
fun NeighborCard(label: String, song: Song?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val a1 = LocalAccent.current
    Glass(modifier.clickable(enabled = song != null, onClick = onClick), corner = 16.dp) {
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtThumb(song, Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 9.sp, color = a1, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                Text(song?.title ?: "—", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Vertical slider for EQ bands (-12..+12 dB). */
@Composable
fun VSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val a1 = LocalAccent.current
    val a2 = LocalAccent2.current
    val cb by rememberUpdatedState(onChange)
    fun toValue(y: Float, h: Float): Float = (((1f - y / h) * 24f - 12f) * 2f).roundToInt() / 2f
    Canvas(
        modifier
            .pointerInput(Unit) { detectTapGestures { cb(toValue(it.y, size.height.toFloat()).coerceIn(-12f, 12f)) } }
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    cb(toValue(change.position.y, size.height.toFloat()).coerceIn(-12f, 12f))
                }
            }
    ) {
        val cx = size.width / 2
        val track = 6.dp.toPx()
        drawRoundRect(Color.White.copy(0.15f), Offset(cx - track / 2, 0f), Size(track, size.height), CornerRadius(track / 2))
        val yv = (1f - (value + 12f) / 24f) * size.height
        val y0 = size.height / 2
        drawRoundRect(
            Brush.verticalGradient(listOf(a1, a2.copy(0.6f))),
            Offset(cx - track / 2, minOf(yv, y0)), Size(track, kotlin.math.abs(yv - y0)), CornerRadius(track / 2)
        )
        drawCircle(Brush.radialGradient(listOf(a1.copy(0.6f), Color.Transparent), center = Offset(cx, yv), radius = 20.dp.toPx()), 20.dp.toPx(), Offset(cx, yv))
        drawCircle(Color.White, 9.dp.toPx(), Offset(cx, yv))
        drawCircle(a1, 5.dp.toPx(), Offset(cx, yv))
    }
}

/** Developer credit on a frosted, blurry-looking dark panel so it stays readable over the hologram. */
@Composable
fun HoloCredit(modifier: Modifier = Modifier) {
    val a1 = LocalAccent.current
    val flick by rememberInfiniteTransition(label = "credit").animateFloat(0.8f, 1f, infiniteRepeatable(tween(1300), RepeatMode.Reverse), label = "f")
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .shadow(12.dp, shape, ambientColor = a1, spotColor = a1)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xCC0A1430), Color(0xE6050B1E))))
            .border(1.dp, Brush.horizontalGradient(listOf(a1.copy(0.8f), Color.White.copy(0.2f), a1.copy(0.8f))), shape)
    ) {
        Text(
            "Developed by Md. Rezwanul Islam",
            Modifier.padding(horizontal = 16.dp, vertical = 7.dp).alpha(flick),
            style = TextStyle(
                brush = Brush.horizontalGradient(listOf(Color.White, a1, Color.White)),
                fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                shadow = Shadow(a1.copy(0.9f), blurRadius = 24f)
            )
        )
    }
}
