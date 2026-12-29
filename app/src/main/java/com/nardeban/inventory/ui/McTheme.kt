package com.nardeban.inventory.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nardeban.inventory.R
import com.nardeban.inventory.audio.Sounds
import kotlin.math.roundToInt

val McFont = FontFamily(Font(R.font.pixel))
val McFontFa = FontFamily(Font(R.font.pixel_fa))

fun containsPersian(text: String): Boolean = text.any { c ->
    c in '\u0600'..'\u06FF' ||
        c in '\u0750'..'\u077F' ||
        c in '\uFB50'..'\uFDFF' ||
        c in '\uFE70'..'\uFEFF'
}

fun fontFor(text: String): FontFamily = if (containsPersian(text)) McFontFa else McFont

object Mc {
    val LoadingRed = Color(0xFFEF323D)
    val Panel = Color(0xFFC6C6C6)
    val PanelLight = Color(0xFFFFFFFF)
    val PanelDark = Color(0xFF555555)
    val Slot = Color(0xFF8B8B8B)
    val SlotDark = Color(0xFF373737)
    val Text = Color(0xFF404040)
    val TextShadow = Color(0xFF3F3F3F)
    val Button = Color(0xFF6F6F6F)
    val ButtonLight = Color(0xFFA9A9A9)
    val ButtonDark = Color(0xFF3A3A3A)
    val ButtonHot = Color(0xFF7C88D0)
    val Danger = Color(0xFF9A3B3B)
}

/** Flat pixel bevel: light top/left edge, dark bottom/right edge, optional black outline. */
fun Modifier.mcBevel(
    face: Color,
    light: Color,
    dark: Color,
    edge: Dp = 3.dp,
    outline: Dp = 0.dp
): Modifier = drawBehind {
    val o = outline.toPx().roundToInt().toFloat()
    val e = edge.toPx().roundToInt().coerceAtLeast(1).toFloat()
    val iw = size.width - 2 * o
    val ih = size.height - 2 * o
    if (o > 0f) drawRect(Color.Black)
    drawRect(face, Offset(o, o), Size(iw, ih))
    drawRect(light, Offset(o, o), Size(iw, e))
    drawRect(light, Offset(o, o), Size(e, ih))
    drawRect(dark, Offset(o, o + ih - e), Size(iw, e))
    drawRect(dark, Offset(o + iw - e, o), Size(e, ih))
    drawRect(face, Offset(o + iw - e, o), Size(e, e))
    drawRect(face, Offset(o, o + ih - e), Size(e, e))
}

/** Pixel-font text. `size` is the em height; one font pixel = size / 8. */
@Composable
fun McText(
    text: String,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    color: Color = Mc.Text,
    shadow: Boolean = false,
    textAlign: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE
) {
    val density = LocalDensity.current
    val fontSize = with(density) { size.toSp() }
    val off = with(density) { (size / 8).toPx() }
    // Pixel Persian and Latin fonts have different glyph coverage. Style each run
    // separately so digits and punctuation in mixed labels never fall back to the system font.
    val styledText = remember(text) {
        buildAnnotatedString {
            if (text.isNotEmpty()) {
                var runStart = 0
                var persianRun = containsPersian(text[0].toString())
                for (i in 1..text.length) {
                    val nextPersian = i < text.length && containsPersian(text[i].toString())
                    if (i == text.length || nextPersian != persianRun) {
                        append(text.substring(runStart, i))
                        addStyle(
                            SpanStyle(fontFamily = if (persianRun) McFontFa else McFont),
                            runStart,
                            i
                        )
                        runStart = i
                        persianRun = nextPersian
                    }
                }
            }
        }
    }
    BasicText(
        text = styledText,
        modifier = modifier,
        maxLines = maxLines,
        overflow = if (maxLines == 1) TextOverflow.Ellipsis else TextOverflow.Clip,
        style = TextStyle(
            fontFamily = fontFor(text),
            fontSize = fontSize,
            color = color,
            textAlign = textAlign,
            shadow = if (shadow) Shadow(Mc.TextShadow, Offset(off, off), 0f) else null
        )
    )
}

@Composable
fun McPanel(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .mcBevel(Mc.Panel, Mc.PanelLight, Mc.PanelDark, edge = 3.dp, outline = 3.dp)
            .padding(12.dp),
        content = content
    )
}

/** Inventory slot: dark top/left, white bottom/right, white overlay while pressed. */
@Composable
fun McSlot(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit = {}
) {
    if (onClick == null) {
        Box(
            modifier.mcBevel(Mc.Slot, Mc.SlotDark, Color.White, edge = 2.dp),
            content = content
        )
        return
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier
            .mcBevel(Mc.Slot, Mc.SlotDark, Color.White, edge = 2.dp)
            .clickable(
                interactionSource = source, indication = null,
                onClick = { Sounds.click(); onClick() }
            )
    ) {
        content()
        if (pressed) {
            Box(
                Modifier
                    .matchParentSize()
                    .padding(2.dp)
                    .background(Color(0x80FFFFFF))
            )
        }
    }
}

@Composable
fun McButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    face: Color = Mc.Button,
    size: Dp = 16.dp,
    minHeight: Dp = 40.dp,
    maxLines: Int = 1,
    icon: ImageBitmap? = null,
    iconDescription: String? = null,
    showTextWithIcon: Boolean = false
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val bg = when {
        !enabled -> Color(0xFF454545)
        pressed || highlighted -> Mc.ButtonHot
        else -> face
    }
    Box(
        modifier
            .heightIn(min = minHeight)
            .mcBevel(bg, if (enabled) Mc.ButtonLight else Color(0xFF5A5A5A), Mc.ButtonDark, edge = 2.dp, outline = 2.dp)
            .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = { Sounds.click(); onClick() })
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (icon != null && showTextWithIcon) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                McText(
                    text, Modifier.weight(1f), size = size,
                    color = if (enabled) Color.White else Color(0xFF9A9A9A),
                    shadow = enabled,
                    maxLines = maxLines
                )
                Image(
                    bitmap = icon,
                    contentDescription = iconDescription ?: text,
                    modifier = Modifier.size(32.dp),
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.None
                )
            }
        } else if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = iconDescription ?: text,
                modifier = Modifier.size(32.dp),
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None
            )
        } else {
            McText(
                text, size = size,
                color = if (enabled) Color.White else Color(0xFF9A9A9A),
                shadow = enabled,
                maxLines = maxLines
            )
        }
    }
}

/** Black text box with a light grey outline, like Minecraft's text fields. */
@Composable
fun McField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    textAlign: TextAlign = TextAlign.Start,
    singleLine: Boolean = true
) {
    val fontSize = with(LocalDensity.current) { 16.dp.toSp() }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black)
            .border(2.dp, Color(0xFFA0A0A0))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        maxLines = if (singleLine) 1 else 5,
        textStyle = TextStyle(
            fontFamily = fontFor(value), fontSize = fontSize, color = Color.White, textAlign = textAlign
        ),
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            capitalization = if (keyboardType == KeyboardType.Text) (if (singleLine) KeyboardCapitalization.Words else KeyboardCapitalization.Sentences)
            else KeyboardCapitalization.None
        ),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.TopStart) {
                if (value.isEmpty()) McText(placeholder, color = Color(0xFF777777))
                inner()
            }
        }
    )
}
