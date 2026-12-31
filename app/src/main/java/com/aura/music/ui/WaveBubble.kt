package com.aura.music.ui

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.music.domain.AudioAnalysis
import com.aura.music.domain.Lyrics
import com.aura.music.domain.PlaybackUiState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Native, playback-driven liquid-glass bubble. Only the canvas draw phase changes per frame. */
@Composable
fun AuraWaveBubble(
    playback: PlaybackUiState,
    analysis: AudioAnalysis,
    lyrics: Lyrics?,
    modifier: Modifier = Modifier,
    diameter: Dp = 250.dp,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playback.isPlaying, reduceMotion) {
        if (!playback.isPlaying || reduceMotion) return@LaunchedEffect
        while (true) {
            withFrameNanos { phase = it / 1_000_000_000f }
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        LiquidGlassSurface(
            modifier = Modifier.size(diameter),
            shape = CircleShape,
            onClick = onClick,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val primary = MaterialTheme.colorScheme.primary
                val secondary = MaterialTheme.colorScheme.secondary
                val highlight = MaterialTheme.colorScheme.onSurface
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = min(size.width, size.height) * 0.37f
                    drawCircle(
                        color = primary.copy(alpha = 0.08f),
                        radius = radius * 1.12f,
                        center = center,
                    )
                    val energies = floatArrayOf(
                        analysis.low.coerceIn(0f, 1f),
                        analysis.mid.coerceIn(0f, 1f),
                        analysis.high.coerceIn(0f, 1f),
                    )
                    val colors = listOf(primary, secondary, highlight)
                    energies.forEachIndexed { layer, energy ->
                        val path = Path()
                        val points = 72
                        for (index in 0..points) {
                            val angle = index / points.toFloat() * PI.toFloat() * 2f
                            val wave = sin(
                                angle * 3f + phase * (1.2f + layer * 0.35f) + layer,
                            ) * radius * (0.018f + energy * 0.075f)
                            val r = radius * (0.72f + layer * 0.12f) + wave
                            val point = Offset(
                                center.x + cos(angle) * r,
                                center.y + sin(angle) * r,
                            )
                            if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                        }
                        path.close()
                        drawPath(
                            path = path,
                            color = colors[layer].copy(alpha = 0.18f + energy * 0.42f),
                            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                    val arcRadius = radius * 0.94f
                    drawArc(
                        color = highlight.copy(alpha = 0.34f),
                        startAngle = 205f,
                        sweepAngle = 92f,
                        useCenter = false,
                        topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                        size = Size(arcRadius * 2f, arcRadius * 2f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                val currentLine = lyrics?.let { value ->
                    val index = value.syncedLines.indexOfLast { it.startMs <= playback.positionMs }
                    value.syncedLines.getOrNull(index)
                }
                val plainExcerpt = lyrics?.plainText?.lineSequence()
                    ?.map { it.trim() }
                    ?.firstOrNull { it.isNotEmpty() }
                val bubbleText = currentLine?.text ?: plainExcerpt
                    ?: playback.currentTrack?.title ?: "AURA"
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(if (compact) 12.dp else 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = bubbleText,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = if (compact) 2 else 3,
                    )
                    if (!compact && playback.currentTrack != null && currentLine == null && plainExcerpt == null) {
                        Text(
                            text = playback.currentTrack.artist,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    if (lyrics?.isGenerated == true) {
                        Text(
                            text = if (compact) "AI ORIGINAL" else "AURA ORIGINAL · AI-GENERATED",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = if (compact) 7.sp else 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = if (compact) 5.dp else 12.dp),
                        )
                    }
                }
            }
        }
    }
}

/** A compact playback-only overlay; the full player and lyrics screens own their larger bubbles. */
@Composable
fun FloatingPlaybackBubble(
    playback: PlaybackUiState,
    analysis: AudioAnalysis,
    lyrics: Lyrics?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!playback.isPlaying || playback.currentTrack == null) return
    AuraWaveBubble(
        playback = playback,
        analysis = analysis,
        lyrics = lyrics,
        modifier = modifier.size(112.dp),
        diameter = 112.dp,
        compact = true,
        onClick = onOpen,
    )
}
