package com.nardeban.inventory.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Red screen with NARDEBAN in the pixel font. The size snaps to whole font pixels so it stays crisp. */
@Composable
fun LoadingScreen(onSkip: () -> Unit) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Mc.LoadingRed)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onSkip
            ),
        contentAlignment = Alignment.Center
    ) {
        val em = ((maxWidth.value * 0.85f / 6f / 8f).toInt().coerceIn(1, 12) * 8).dp
        McText("NARDEBAN", size = em, color = Color.White, shadow = true)
    }
}
