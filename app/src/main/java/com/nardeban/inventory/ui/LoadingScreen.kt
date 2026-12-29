package com.nardeban.inventory.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Red loading screen with NARIMAN in the pixel font. The size snaps to whole font pixels so it stays crisp. */
@Composable
fun LoadingScreen() {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Mc.LoadingRed),
        contentAlignment = Alignment.Center
    ) {
        val em = ((maxWidth.value * 0.85f / 6f / 8f).toInt().coerceIn(1, 12) * 8).dp
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            McText("NARIMAN", size = em, color = Color.White, shadow = true)
            McText(
                "IMMORTAL_MGS",
                Modifier.padding(top = 8.dp),
                size = (em * 0.35f).coerceAtLeast(12.dp),
                color = Color.White,
                shadow = true
            )
        }
        McText(
            "چکسحج!",
            Modifier
                .align(Alignment.TopEnd)
                .safeDrawingPadding()
                .padding(16.dp),
            size = 24.dp,
            color = Color.White,
            shadow = true
        )
    }
}
