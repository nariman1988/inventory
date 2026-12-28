package com.nardeban.inventory.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

/**
 * Square crop & zoom dialog for item pictures.
 * Drag to move, pinch or use -/+ to zoom. Returns normalized (centerX, centerY, zoom) to save.
 */
@Composable
fun ImageCropDialog(
    bitmap: Bitmap,
    onConfirm: (centerX: Float, centerY: Float, zoom: Float) -> Unit,
    onCancel: () -> Unit
) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    var zoom by remember { mutableFloatStateOf(1f) }
    var centerX by remember { mutableFloatStateOf(0.5f) }
    var centerY by remember { mutableFloatStateOf(0.5f) }

    val baseSide = remember(bitmap) { minOf(bitmap.width, bitmap.height).toFloat() }

    fun clampAndSet(newCx: Float, newCy: Float, newZoom: Float) {
        val z = newZoom.coerceIn(1f, 5f)
        val cropSide = baseSide / z
        val halfW = (cropSide / 2f) / bitmap.width
        val halfH = (cropSide / 2f) / bitmap.height
        zoom = z
        centerX = newCx.coerceIn(halfW, 1f - halfW)
        centerY = newCy.coerceIn(halfH, 1f - halfH)
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        McPanel(Modifier.padding(16.dp).widthIn(max = 420.dp).fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                McText("Crop image")
                McText("Drag to move, pinch or use - / + to zoom.", size = 14.dp)

                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .background(Color.Black)
                        .clipToBounds()
                        .border(2.dp, Mc.PanelLight)
                        .pointerInput(bitmap) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                val z = (zoom * gestureZoom).coerceIn(1f, 5f)
                                val cropSide = baseSide / z
                                val viewSize = size.width.toFloat().coerceAtLeast(1f)
                                val dx = -pan.x / viewSize * cropSide / bitmap.width
                                val dy = -pan.y / viewSize * cropSide / bitmap.height
                                clampAndSet(centerX + dx, centerY + dy, z)
                            }
                        }
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val cropSide = (baseSide / zoom).coerceAtLeast(1f)
                        val left = (centerX * bitmap.width - cropSide / 2f)
                            .coerceIn(0f, bitmap.width - cropSide)
                        val top = (centerY * bitmap.height - cropSide / 2f)
                            .coerceIn(0f, bitmap.height - cropSide)
                        drawImage(
                            image = image,
                            srcOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                            srcSize = IntSize(
                                cropSide.roundToInt().coerceIn(1, bitmap.width),
                                cropSide.roundToInt().coerceIn(1, bitmap.height)
                            ),
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    McButton("-", { clampAndSet(centerX, centerY, zoom - 0.5f) }, Modifier.weight(1f), enabled = zoom > 1f)
                    McButton("+", { clampAndSet(centerX, centerY, zoom + 0.5f) }, Modifier.weight(1f), enabled = zoom < 5f)
                    McButton("Reset", { clampAndSet(0.5f, 0.5f, 1f) }, Modifier.weight(1f))
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    McButton("Use", { onConfirm(centerX, centerY, zoom) }, Modifier.weight(1f))
                    McButton("Cancel", onCancel, Modifier.weight(1f))
                }
            }
        }
    }
}
