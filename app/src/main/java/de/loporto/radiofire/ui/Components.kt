package de.loporto.radiofire.ui

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.imageLoader
import coil.request.ImageRequest
import de.loporto.radiofire.data.Station
import de.loporto.radiofire.playback.RadioEngine
import de.loporto.radiofire.playback.SpectrumAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

/** Fokussierbare Fläche für die Fernbedienung (OK = Klick, lange drücken = onLongClick). */
@Composable
fun FocusSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(50),
    container: Color = Color.Transparent,
    focusedContainer: Color = RF.Text,
    contentColor: Color = RF.Text,
    focusedContentColor: Color = RF.Bg,
    focusedScale: Float = 1.06f,
    ring: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container,
            contentColor = contentColor,
            focusedContainerColor = focusedContainer,
            focusedContentColor = focusedContentColor,
            pressedContainerColor = focusedContainer,
            pressedContentColor = focusedContentColor,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = focusedScale),
        border = if (ring) ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.5.dp, RF.Text), shape = shape),
        ) else ClickableSurfaceDefaults.border(),
        content = content,
    )
}

@Composable
fun Pill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    glyph: G? = null,
    onLongClick: (() -> Unit)? = null,
) {
    FocusSurface(
        onClick = onClick,
        modifier = modifier,
        onLongClick = onLongClick,
        container = if (selected) RF.PanelHi else Color.Transparent,
        contentColor = if (selected) RF.Text else RF.Dim,
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (glyph != null) {
                Glyph(glyph, 15.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(text, fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
fun RoundButton(
    glyph: G,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    primary: Boolean = false,
    tint: Color? = null,
) {
    FocusSurface(
        onClick = onClick,
        modifier = modifier.size(size),
        shape = CircleShape,
        container = if (primary) RF.Text.copy(alpha = 0.14f) else Color.Transparent,
        contentColor = tint ?: RF.Text,
        focusedScale = 1.12f,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Glyph(glyph, size * 0.42f) }
    }
}

enum class G { Play, Pause, Next, Prev, Plus, Check, Heart, Search, Back30, Fwd30, Trash, Left, Right, Edit, List }

/** Schlanke, selbst gezeichnete Symbole. */
@Composable
fun Glyph(g: G, size: Dp = 20.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(vararg pts: Float) = Path().apply {
            moveTo(pts[0] * w, pts[1] * h)
            var i = 2
            while (i < pts.size) { lineTo(pts[i] * w, pts[i + 1] * h); i += 2 }
        }
        when (g) {
            G.Play -> drawPath(p(.26f, .14f, .86f, .5f, .26f, .86f).apply { close() }, color)
            G.Pause -> {
                drawRoundRect(color, Offset(.2f * w, .15f * h), Size(.2f * w, .7f * h), CornerRadius(w * .05f))
                drawRoundRect(color, Offset(.6f * w, .15f * h), Size(.2f * w, .7f * h), CornerRadius(w * .05f))
            }
            G.Next -> {
                drawPath(p(.14f, .18f, .64f, .5f, .14f, .82f).apply { close() }, color)
                drawRoundRect(color, Offset(.7f * w, .18f * h), Size(.14f * w, .64f * h), CornerRadius(w * .04f))
            }
            G.Prev -> {
                drawPath(p(.86f, .18f, .36f, .5f, .86f, .82f).apply { close() }, color)
                drawRoundRect(color, Offset(.16f * w, .18f * h), Size(.14f * w, .64f * h), CornerRadius(w * .04f))
            }
            G.Plus -> {
                drawLine(color, Offset(.5f * w, .18f * h), Offset(.5f * w, .82f * h), w * .1f, StrokeCap.Round)
                drawLine(color, Offset(.18f * w, .5f * h), Offset(.82f * w, .5f * h), w * .1f, StrokeCap.Round)
            }
            G.Check -> drawPath(p(.18f, .52f, .41f, .74f, .84f, .28f), color, style = stroke)
            G.Heart -> drawPath(Path().apply {
                moveTo(.5f * w, .86f * h)
                cubicTo(.08f * w, .6f * h, .02f * w, .32f * h, .22f * w, .2f * h)
                cubicTo(.36f * w, .12f * h, .47f * w, .2f * h, .5f * w, .3f * h)
                cubicTo(.53f * w, .2f * h, .64f * w, .12f * h, .78f * w, .2f * h)
                cubicTo(.98f * w, .32f * h, .92f * w, .6f * h, .5f * w, .86f * h)
                close()
            }, color)
            G.Search -> {
                drawCircle(color, radius = .26f * w, center = Offset(.43f * w, .43f * h), style = stroke)
                drawLine(color, Offset(.63f * w, .63f * h), Offset(.85f * w, .85f * h), w * .1f, StrokeCap.Round)
            }
            G.Back30, G.Fwd30 -> {
                val flip = g == G.Back30
                fun x(v: Float) = if (flip) (1 - v) * w else v * w
                drawPath(Path().apply {
                    moveTo(x(.5f), .2f * h); lineTo(x(.78f), .4f * h); lineTo(x(.5f), .6f * h); close()
                }, color)
                drawPath(Path().apply {
                    moveTo(x(.22f), .2f * h); lineTo(x(.5f), .4f * h); lineTo(x(.22f), .6f * h); close()
                }, color)
                drawLine(color, Offset(.2f * w, .82f * h), Offset(.8f * w, .82f * h), w * .08f, StrokeCap.Round)
            }
            G.Trash -> {
                drawLine(color, Offset(.18f * w, .26f * h), Offset(.82f * w, .26f * h), w * .09f, StrokeCap.Round)
                drawPath(p(.28f, .3f, .33f, .86f, .67f, .86f, .72f, .3f), color, style = stroke)
                drawLine(color, Offset(.42f * w, .16f * h), Offset(.58f * w, .16f * h), w * .09f, StrokeCap.Round)
            }
            G.Left -> drawPath(p(.62f, .2f, .32f, .5f, .62f, .8f), color, style = stroke)
            G.Right -> drawPath(p(.38f, .2f, .68f, .5f, .38f, .8f), color, style = stroke)
            G.Edit -> {
                drawLine(color, Offset(.24f * w, .76f * h), Offset(.74f * w, .26f * h), w * .12f, StrokeCap.Round)
                drawLine(color, Offset(.18f * w, .86f * h), Offset(.82f * w, .86f * h), w * .06f, StrokeCap.Round)
            }
            G.List -> for (i in 0..2) {
                val y = (.25f + i * .25f) * h
                drawCircle(color, w * .06f, Offset(.18f * w, y))
                drawLine(color, Offset(.34f * w, y), Offset(.84f * w, y), w * .08f, StrokeCap.Round)
            }
        }
    }
}

/** Senderlogo im iOS-Stil: Logo auf heller Kachel, sonst eleganter Farbverlauf mit Initialen. */
@Composable
fun StationLogo(
    station: Station?,
    modifier: Modifier = Modifier,
    corner: Dp = 22.dp,
    textSize: TextUnit = 26.sp,
) {
    val shape = RoundedCornerShape(corner)
    val name = station?.name.orEmpty()
    Box(modifier.clip(shape)) {
        Monogram(name, Modifier.fillMaxSize(), textSize)
        val logo = station?.logo.orEmpty()
        if (logo.isNotBlank()) {
            val painter = rememberAsyncImagePainter(logo)
            val ok = painter.state is AsyncImagePainter.State.Success
            Box(
                Modifier.fillMaxSize().background(if (ok) RF.LogoBg else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painter,
                    contentDescription = name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(0.8f).alpha(if (ok) 1f else 0f),
                )
            }
        }
    }
}

@Composable
private fun Monogram(name: String, modifier: Modifier, textSize: TextUnit) {
    val hue = (abs(name.hashCode()) % 360).toFloat()
    val brush = remember(hue) {
        Brush.linearGradient(
            listOf(Color.hsl(hue, 0.55f, 0.45f), Color.hsl((hue + 35f) % 360f, 0.6f, 0.25f))
        )
    }
    val words = name.split(' ', '-', '.').filter { it.isNotBlank() }
    val initials = when {
        words.isEmpty() -> "♪"
        words.size == 1 && words[0].length <= 5 -> words[0]
        words.size == 1 -> words[0].take(1)
        else -> words.take(2).joinToString("") { it.take(1) }
    }.uppercase()
    Box(modifier.background(brush), contentAlignment = Alignment.Center) {
        Text(
            initials, color = Color.White, fontSize = textSize, fontWeight = FontWeight.Bold,
            maxLines = 1, textAlign = TextAlign.Center,
        )
    }
}

/** Kleine Pegel-Anzeige (3 Balken) für „läuft gerade“. */
@Composable
fun MiniBars(engine: RadioEngine, active: Boolean, color: Color = RF.Accent, modifier: Modifier = Modifier) {
    val levels = remember { FloatArray(3) }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(active) {
        while (true) withFrameNanos { t ->
            val bands = engine.spectrum.current()
            for (i in 0..2) {
                val src = if (active) bands.getOrElse(4 + i * 12) { 0f } else 0f
                val target = max(0.18f, src)
                levels[i] += (target - levels[i]) * 0.35f
            }
            tick = t
        }
    }
    Canvas(modifier.size(14.dp, 12.dp)) {
        tick
        val bw = size.width / 5
        for (i in 0..2) {
            val h = size.height * levels[i]
            drawRoundRect(color, Offset(i * bw * 2, size.height - h), Size(bw, h), CornerRadius(bw / 2))
        }
    }
}

/** Großer Spektrum-Equalizer mit Spitzenmarken und Spiegelung. */
@Composable
fun SpectrumView(engine: RadioEngine, active: Boolean, color: Color, modifier: Modifier = Modifier) {
    val n = SpectrumAnalyzer.BANDS
    val display = remember { FloatArray(n) }
    val peaks = remember { FloatArray(n) }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(active) {
        while (true) withFrameNanos { t ->
            val target = if (active) engine.spectrum.current() else null
            for (i in 0 until n) {
                val tv = target?.get(i) ?: 0f
                display[i] = if (tv > display[i]) display[i] + (tv - display[i]) * 0.6f else display[i] * 0.88f + tv * 0.12f
                peaks[i] = max(peaks[i] - 0.006f, display[i])
            }
            tick = t
        }
    }
    Canvas(modifier) {
        tick
        val slot = size.width / n
        val barW = slot * 0.58f
        val base = size.height * 0.8f
        val bright = color
        for (i in 0 until n) {
            val x = i * slot + (slot - barW) / 2
            val h = max(display[i], 0.012f) * base
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(bright, bright.copy(alpha = 0.35f)), startY = base - h, endY = base),
                topLeft = Offset(x, base - h), size = Size(barW, h), cornerRadius = CornerRadius(barW / 2),
            )
            drawRoundRect(
                color = bright.copy(alpha = 0.10f),
                topLeft = Offset(x, base + 4f), size = Size(barW, h * 0.22f), cornerRadius = CornerRadius(barW / 2),
            )
            val py = base - peaks[i] * base - 6f
            drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(x, py), Size(barW, 3f), CornerRadius(1.5f))
        }
    }
}

/** Weiches Farblicht im Hintergrund. */
@Composable
fun AmbientGlow(color: Color, alpha: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(
            Brush.radialGradient(
                listOf(color.copy(alpha = alpha), Color.Transparent),
                center = Offset(size.width * 0.18f, size.height * 0.1f),
                radius = size.width * 0.75f,
            )
        )
        drawRect(
            Brush.radialGradient(
                listOf(color.copy(alpha = alpha * 0.45f), Color.Transparent),
                center = Offset(size.width * 0.95f, size.height * 1.05f),
                radius = size.width * 0.6f,
            )
        )
    }
}

/** Leitet eine Akzentfarbe aus Cover/Logo ab. */
@Composable
fun rememberAmbientColor(url: String?, fallback: Color = RF.Accent): Color {
    val context = LocalContext.current
    var color by remember { mutableStateOf(fallback) }
    LaunchedEffect(url) {
        if (url.isNullOrBlank()) { color = fallback; return@LaunchedEffect }
        val req = ImageRequest.Builder(context).data(url).allowHardware(false).size(128).build()
        val bmp = (context.imageLoader.execute(req).drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
        val palette = withContext(Dispatchers.Default) { Palette.from(bmp).generate() }
        val sw = palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.mutedSwatch ?: palette.dominantSwatch
        color = sw?.let { s ->
            val hsl = s.hsl
            if (hsl[1] < 0.15f) fallback else Color.hsl(hsl[0], hsl[1].coerceIn(0.45f, 0.85f), hsl[2].coerceIn(0.5f, 0.65f))
        } ?: fallback
    }
    return animateColorAsState(color, tween(1200), label = "ambient").value
}

@Composable
fun EmptyState(title: String, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = RF.Text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(text, fontSize = 14.sp, color = RF.Dim, textAlign = TextAlign.Center, modifier = Modifier.width(460.dp))
        if (action != null) {
            Spacer(Modifier.height(22.dp))
            action()
        }
    }
}

@Composable
fun CenterNote(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 15.sp, color = RF.Dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
