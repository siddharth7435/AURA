package com.aura.music.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * A lightweight glass surface with a tinted refraction-like gradient, specular edge and spring press.
 * It intentionally avoids a full-screen blur pass so lists and playback remain responsive.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "glassPress",
    )
    val surface = MaterialTheme.colorScheme.surface
    val primary = MaterialTheme.colorScheme.primary
    val clickModifier = onClick?.let { action ->
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = action,
        )
    } ?: Modifier
    Box(
        modifier = modifier
            .then(clickModifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        surface.copy(alpha = 0.78f),
                        surface.copy(alpha = 0.42f),
                        primary.copy(alpha = 0.14f),
                    ),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.42f),
                        primary.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.06f),
                    ),
                ),
                shape = shape,
            ),
    ) {
        Box(
            modifier = Modifier.matchParentSize().background(
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.10f),
                        Color.Transparent,
                        primary.copy(alpha = 0.05f),
                    ),
                ),
            ),
        )
        content()
    }
}

/** Ambient color fields provide depth without continuously recomposing the whole screen. */
@Composable
fun LiquidBackground(modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    Box(
        modifier = modifier.fillMaxSize().background(
            Brush.linearGradient(
                colors = listOf(
                    background,
                    background.copy(alpha = 0.94f),
                    primary.copy(alpha = 0.08f),
                ),
            ),
        ),
    ) {
        Box(
            modifier = Modifier.align(Alignment.TopEnd).size(240.dp).background(
                Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.20f), Color.Transparent),
                ),
                shape = CircleShape,
            ),
        )
        Box(
            modifier = Modifier.align(Alignment.BottomStart).size(280.dp).background(
                Brush.radialGradient(
                    colors = listOf(secondary.copy(alpha = 0.13f), Color.Transparent),
                ),
                shape = CircleShape,
            ),
        )
    }
}
