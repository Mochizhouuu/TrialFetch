package com.trialfetch.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import com.trialfetch.app.ui.theme.Space
import kotlin.math.roundToInt

/** Dimensi penggeser halaman reader, semuanya diturunkan dari token Space. */
private val SliderThumbWidth = Space.sm
private val SliderThumbHeight = Space.xl + Space.sm
private val SliderTrackHeight = Space.md
private val SliderKnobRadius = Space.xs * 0.5f
private val SliderDotRadius = Space.xs * 0.4f
private val SliderMinDotSpacing = Space.xs

/** Track dasar & titik halaman adalah turunan onSurface, bukan warna baru. */
private const val SLIDER_TRACK_ALPHA = 0.14f
private const val SLIDER_DOT_ALPHA = 0.65f

/**
 * Penggeser halaman reader: track kapsul bertitik (satu titik per halaman
 * selama jaraknya cukup), isi progres tinta, dan thumb kapsul tinggi.
 * [reversed] membalik arah isi untuk mode kanan-ke-kiri. Area sentuh 48dp;
 * semantik progress bar + setProgress menjaga TalkBack tetap bisa menggeser.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReaderPageSlider(
    value: Int,
    max: Int,
    description: String,
    onSeek: (Int) -> Unit,
    modifier: Modifier = Modifier,
    reversed: Boolean = false
) {
    val safeMax = max.coerceAtLeast(0)
    val shown = value.coerceIn(0, safeMax)
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = SLIDER_TRACK_ALPHA)
    val dotColor = MaterialTheme.colorScheme.onSurface.copy(alpha = SLIDER_DOT_ALPHA)
    val currentOnSeek by rememberUpdatedState(onSeek)
    var dragValue by remember { mutableStateOf<Int?>(null) }
    val display = (dragValue ?: shown).coerceIn(0, safeMax)
    val rangeEnd = safeMax.coerceAtLeast(1)
    val steps = (safeMax - 1).coerceAtLeast(0)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(Space.touch)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = display.toFloat(),
                    range = 0f..rangeEnd.toFloat(),
                    steps = steps
                )
                setProgress { target ->
                    val page = target.roundToInt().coerceIn(0, safeMax)
                    dragValue = null
                    currentOnSeek(page)
                    true
                }
            }
            .pointerInput(safeMax, reversed) {
                if (safeMax <= 0) return@pointerInput
                awaitEachGesture {
                    val inset = SliderThumbWidth.toPx() / 2f
                    val span = (size.width - inset * 2f).coerceAtLeast(1f)
                    fun seekAt(x: Float) {
                        val raw = ((x - inset) / span).coerceIn(0f, 1f)
                        val fraction = if (reversed) 1f - raw else raw
                        val page = (fraction * safeMax).roundToInt().coerceIn(0, safeMax)
                        if (page != dragValue) {
                            dragValue = page
                            currentOnSeek(page)
                        }
                    }
                    val down = awaitFirstDown(requireUnconsumed = false)
                    seekAt(down.position.x)
                    down.consume()
                    try {
                        // Ikuti pointer utama sampai terangkat; konsumsi
                        // juga event angkat agar ketukan di slider tidak
                        // diteruskan ke detektor ketuk root (yang akan
                        // menyembunyikan bilah).
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            seekAt(change.position.x)
                            change.consume()
                        }
                    } finally {
                        dragValue = null
                    }
                }
            }
    ) {
        val trackHeight = SliderTrackHeight.toPx()
        val thumbWidth = SliderThumbWidth.toPx()
        val thumbHeight = SliderThumbHeight.toPx()
        val knobRadius = SliderKnobRadius.toPx()
        val dotRadius = SliderDotRadius.toPx()
        val inset = thumbWidth / 2f
        val centerY = size.height / 2f
        val left = inset
        val right = size.width - inset
        val usable = (right - left).coerceAtLeast(0f)
        val fraction = if (safeMax <= 0) 0f else display.toFloat() / safeMax
        val startX = if (reversed) right else left
        val endX = if (reversed) left else right
        val thumbX = startX + (endX - startX) * fraction

        // 1. Track dasar kapsul.
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(left, centerY - trackHeight / 2f),
            size = Size(usable, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f)
        )
        // 2. Titik tiap halaman selama jarak antar titik masih lega.
        if (safeMax > 0) {
            val spacing = usable / safeMax
            if (spacing >= SliderMinDotSpacing.toPx()) {
                for (i in 1 until safeMax) {
                    val x = startX + (endX - startX) * (i.toFloat() / safeMax)
                    drawCircle(color = dotColor, radius = dotRadius, center = Offset(x, centerY))
                }
            }
        }
        // 3. Isi progres dari sisi awal ke thumb (menutup titik yang sudah lewat).
        val fillStart = minOf(startX, thumbX)
        val fillWidth = maxOf(startX, thumbX) - fillStart
        if (fillWidth > 0f) {
            drawRoundRect(
                color = primary,
                topLeft = Offset(fillStart, centerY - trackHeight / 2f),
                size = Size(fillWidth, trackHeight),
                cornerRadius = CornerRadius(minOf(trackHeight, fillWidth) / 2f)
            )
        }
        // 4. Thumb kapsul tinggi dengan lubang kecil agar tetap beda dari isi.
        drawRoundRect(
            color = primary,
            topLeft = Offset(thumbX - thumbWidth / 2f, centerY - thumbHeight / 2f),
            size = Size(thumbWidth, thumbHeight),
            cornerRadius = CornerRadius(thumbWidth / 2f)
        )
        drawCircle(color = onPrimary, radius = knobRadius, center = Offset(thumbX, centerY))
    }
}
