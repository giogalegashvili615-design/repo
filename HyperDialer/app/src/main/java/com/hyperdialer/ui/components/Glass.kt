package com.hyperdialer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

@Composable
fun GlassPanel(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    radius: Dp = 30.dp,
    tint: Color = Color.White.copy(alpha = 0.12f),
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier = modifier
            .clip(shape)
            .hazeBlur(
                input = HazeInput.Sources(hazeState),
                style = HazeBlurStyle {
                    blurRadius(26.dp)
                    backgroundColor(tint)
                    colorEffects(listOf(HazeColorEffect.tint(tint)))
                },
            )
            .background(tint)
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape),
        content = content,
    )
}

@Composable
fun GlassBar(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) = GlassPanel(
    hazeState = hazeState,
    modifier = modifier.fillMaxWidth(),
    radius = 30.dp,
    tint = Color.White.copy(alpha = 0.14f),
    content = content,
)
