package dev.mehedi.buzhidao.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.mehedi.buzhidao.system.PlacedSticker
import dev.mehedi.buzhidao.system.StickerKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renders all user-placed glossy die-cut kawaii stickers over the iPod chassis.
 * In normal mode, stickers are non-interactive so they never interfere with the Click Wheel.
 * In edit mode, stickers can be dragged directly anywhere on the chassis and tapped to select.
 */
@Composable
fun StickerOverlayLayer(
    stickers: List<PlacedSticker>,
    editMode: Boolean,
    selectedStickerId: String?,
    onSelectSticker: (String) -> Unit,
    onMoveSticker: (id: String, newXFrac: Float, newYFrac: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnSelect by rememberUpdatedState(onSelectSticker)
    val currentOnMove by rememberUpdatedState(onMoveSticker)
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        stickers.forEach { sticker ->
            val baseDp = sticker.kind.defaultSizeDp * sticker.scale
            val sizePx = with(density) { baseDp.dp.toPx() }
            val centerX = (sticker.xFraction * widthPx)
            val centerY = (sticker.yFraction * heightPx)
            val isSelected = editMode && sticker.id == selectedStickerId

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (centerX - sizePx / 2f).roundToInt(),
                            y = (centerY - sizePx / 2f).roundToInt(),
                        )
                    }
                    .size(baseDp.dp)
                    .rotate(sticker.rotationDeg)
                    .then(
                        if (isSelected) {
                            Modifier
                                .border(2.dp, Color(0xFF287DF0), RoundedCornerShape(10.dp))
                                .background(Color(0x22287DF0), RoundedCornerShape(10.dp))
                        } else Modifier
                    )
                    .then(
                        if (editMode) {
                            Modifier
                                .clickable { currentOnSelect(sticker.id) }
                                .pointerInput(sticker.id, widthPx, heightPx) {
                                    var curX = sticker.xFraction
                                    var curY = sticker.yFraction
                                    detectDragGestures(
                                        onDragStart = {
                                            curX = sticker.xFraction
                                            curY = sticker.yFraction
                                            currentOnSelect(sticker.id)
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            curX = (curX + dragAmount.x / widthPx).coerceIn(0.06f, 0.94f)
                                            curY = (curY + dragAmount.y / heightPx).coerceIn(0.09f, 0.95f)
                                            currentOnMove(sticker.id, curX, curY)
                                        },
                                    )
                                }
                        } else Modifier
                    )
            ) {
                DieCutStickerGraphic(
                    kind = sticker.kind,
                    size = baseDp.dp,
                )
            }
        }
    }
}

/**
 * Interactive sticker studio toolbar shown inside the iPod LCD while editing stickers.
 */
@Composable
fun StickerEditorLcdScreen(
    stickers: List<PlacedSticker>,
    selectedStickerId: String?,
    onAddSticker: (StickerKind) -> Unit,
    onRotateSelected: (Float) -> Unit,
    onScaleSelected: (Float) -> Unit,
    onDeleteSelected: () -> Unit,
    onClearAll: () -> Unit,
    onDone: () -> Unit,
) {
    val selected = stickers.firstOrNull { it.id == selectedStickerId }

    Column(
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxSize()
            .background(IpodColors.LcdBackground)
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        // Header instructions
        Column {
            Text(
                text = if (selected != null) "Selected: ${selected.kind.label}" else "Tap a sticker below to add",
                color = IpodColors.PrimaryText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (selected != null) {
                    "Drag on iPod • Wheel: Rotate • ◀◀/▶▶: Size"
                } else {
                    "Drag placed stickers anywhere around the wheel"
                },
                color = IpodColors.SecondaryText,
                fontSize = 10.sp,
            )
        }

        // Sticker tray (scrollable horizontal palette)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        ) {
            items(StickerKind.entries) { kind ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFF2F4F8))
                        .border(1.dp, Color(0xFFD8DEE8), RoundedCornerShape(8.dp))
                        .clickable { onAddSticker(kind) }
                        .padding(horizontal = 7.dp, vertical = 5.dp),
                ) {
                    DieCutStickerGraphic(kind = kind, size = 36.dp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = kind.shortLabel,
                        color = IpodColors.PrimaryText,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Quick action pills
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (selected != null) {
                EditorChip("⟲", Modifier.weight(1f)) { onRotateSelected(-15f) }
                EditorChip("⟳", Modifier.weight(1f)) { onRotateSelected(15f) }
                EditorChip("−", Modifier.weight(1f)) { onScaleSelected(-0.15f) }
                EditorChip("+", Modifier.weight(1f)) { onScaleSelected(0.15f) }
                EditorChip("Del", Modifier.weight(1.2f), danger = true) { onDeleteSelected() }
            } else {
                EditorChip("Clear All (${stickers.size})", Modifier.weight(1f), danger = stickers.isNotEmpty()) {
                    onClearAll()
                }
            }
            EditorChip("Done", Modifier.weight(1.3f), primary = true) { onDone() }
        }
    }
}

@Composable
private fun EditorChip(
    label: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = when {
        primary -> Color(0xFF287DF0)
        danger -> Color(0xFFE5484D)
        else -> Color(0xFFE8ECF2)
    }
    val fg = if (primary || danger) Color.White else IpodColors.PrimaryText
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(26.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .clickable { onClick() }
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/**
 * Hand-crafted glossy die-cut kawaii vinyl stickers with white sticker borders and subtle shadows.
 */
@Composable
fun DieCutStickerGraphic(
    kind: StickerKind,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    when (kind) {
        StickerKind.KAOMOJI_PILL -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = modifier
                    .size(width = size * 1.45f, height = size * 0.68f)
                    .shadow(3.dp, RoundedCornerShape(50))
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
                    .padding(2.5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF23252A))
            ) {
                Text(
                    text = ">ᴗ<✧",
                    color = Color.White,
                    fontSize = (size.value * 0.30f).sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                )
            }
        }

        StickerKind.SUGOI_STAR -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = modifier.size(size)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val outer = starPath(center, size.toPx() * 0.48f, size.toPx() * 0.27f, 5)
                    val inner = starPath(center, size.toPx() * 0.40f, size.toPx() * 0.22f, 5)
                    drawPath(outer, color = Color.White)
                    drawPath(inner, color = Color(0xFFFFB7DC))
                    drawPath(inner, color = Color(0xFFFF88C6), style = Stroke(width = 1.5.dp.toPx()))
                    // Cute tiny kitty face inside star
                    val r = size.toPx() * 0.16f
                    drawCircle(Color.White, radius = r, center = Offset(center.x, center.y - r * 0.15f))
                    drawCircle(Color(0xFF33262E), radius = r * 0.16f, center = Offset(center.x - r * 0.38f, center.y - r * 0.15f))
                    drawCircle(Color(0xFF33262E), radius = r * 0.16f, center = Offset(center.x + r * 0.38f, center.y - r * 0.15f))
                    drawCircle(Color(0xFFFF7EB6), radius = r * 0.18f, center = Offset(center.x - r * 0.62f, center.y + r * 0.08f))
                    drawCircle(Color(0xFFFF7EB6), radius = r * 0.18f, center = Offset(center.x + r * 0.62f, center.y + r * 0.08f))
                }
            }
        }

        else -> {
            Canvas(
                modifier = modifier
                    .size(size)
                    .shadow(2.5.dp, CircleShape, clip = false, ambientColor = Color.Black.copy(alpha = 0.25f))
            ) {
                when (kind) {
                    StickerKind.KITTY_BOW -> drawKittyBow()
                    StickerKind.BUNNY_SHADES -> drawBunnyShades()
                    StickerKind.STRAWBERRY_BEAR -> drawStrawberryBear()
                    StickerKind.BLACK_CAT -> drawBlackCat()
                    StickerKind.CHROME_HEART -> drawChromeHeart()
                    StickerKind.MUSIC_NOTE -> drawMusicNote()
                    StickerKind.CASSETTE -> drawCassette()
                    StickerKind.BUMBLEBEE -> drawBumblebee()
                    StickerKind.CANDY -> drawCandy()
                    StickerKind.DONUT -> drawDonut()
                    StickerKind.PINK_FLOWER -> drawPinkFlower()
                    StickerKind.SPARKLES -> drawSparkles()
                    StickerKind.RIBBON_BOW -> drawRibbonBow()
                    StickerKind.HAPPY_STAR -> drawHappyStar()
                    else -> Unit
                }
            }
        }
    }
}

private fun DrawScope.drawWhiteBackingCircle(radiusFrac: Float = 0.46f) {
    drawCircle(
        color = Color.White,
        radius = size.minDimension * radiusFrac,
        center = center,
    )
}

private fun DrawScope.drawKittyBow() {
    val w = size.width
    val h = size.height
    // White vinyl die-cut silhouette
    drawOval(Color.White, topLeft = Offset(w * 0.05f, h * 0.14f), size = Size(w * 0.90f, h * 0.78f))
    val earL = Path().apply {
        moveTo(w * 0.14f, h * 0.36f)
        lineTo(w * 0.18f, h * 0.06f)
        lineTo(w * 0.42f, h * 0.22f)
        close()
    }
    val earR = Path().apply {
        moveTo(w * 0.86f, h * 0.36f)
        lineTo(w * 0.82f, h * 0.06f)
        lineTo(w * 0.58f, h * 0.22f)
        close()
    }
    drawPath(earL, Color.White)
    drawPath(earR, Color.White)
    // Cream kitty head
    drawOval(Color(0xFFFFFAF5), topLeft = Offset(w * 0.12f, h * 0.22f), size = Size(w * 0.76f, h * 0.64f))
    drawOval(Color(0xFF3A2D32), topLeft = Offset(w * 0.12f, h * 0.22f), size = Size(w * 0.76f, h * 0.64f), style = Stroke(w * 0.045f))
    // Inner ears
    drawCircle(Color(0xFFFFB5D0), radius = w * 0.06f, center = Offset(w * 0.24f, h * 0.23f))
    // Pink ribbon bow on right ear
    drawOval(Color(0xFFE83E8C), topLeft = Offset(w * 0.56f, h * 0.12f), size = Size(w * 0.18f, h * 0.16f))
    drawOval(Color(0xFFE83E8C), topLeft = Offset(w * 0.72f, h * 0.16f), size = Size(w * 0.18f, h * 0.16f))
    drawCircle(Color(0xFFFF7EB6), radius = w * 0.055f, center = Offset(w * 0.72f, h * 0.22f))
    // Eyes, yellow nose, rosy cheeks
    drawCircle(Color(0xFF2B2226), radius = w * 0.042f, center = Offset(w * 0.34f, h * 0.52f))
    drawCircle(Color(0xFF2B2226), radius = w * 0.042f, center = Offset(w * 0.66f, h * 0.52f))
    drawOval(Color(0xFFFFD147), topLeft = Offset(w * 0.45f, h * 0.55f), size = Size(w * 0.10f, h * 0.07f))
    drawCircle(Color(0xFFFF9CC2), radius = w * 0.06f, center = Offset(w * 0.24f, h * 0.60f))
    drawCircle(Color(0xFFFF9CC2), radius = w * 0.06f, center = Offset(w * 0.76f, h * 0.60f))
    // Whiskers
    val ws = Stroke(w * 0.03f, cap = StrokeCap.Round)
    drawLine(Color(0xFF3A2D32), Offset(w * 0.06f, h * 0.52f), Offset(w * 0.19f, h * 0.54f), ws.width)
    drawLine(Color(0xFF3A2D32), Offset(w * 0.06f, h * 0.62f), Offset(w * 0.19f, h * 0.60f), ws.width)
    drawLine(Color(0xFF3A2D32), Offset(w * 0.81f, h * 0.54f), Offset(w * 0.94f, h * 0.52f), ws.width)
    drawLine(Color(0xFF3A2D32), Offset(w * 0.81f, h * 0.60f), Offset(w * 0.94f, h * 0.62f), ws.width)
}

private fun DrawScope.drawBunnyShades() {
    val w = size.width
    val h = size.height
    // White die-cut backing
    drawOval(Color.White, topLeft = Offset(w * 0.22f, h * 0.02f), size = Size(w * 0.22f, h * 0.46f))
    drawOval(Color.White, topLeft = Offset(w * 0.56f, h * 0.02f), size = Size(w * 0.22f, h * 0.46f))
    drawCircle(Color.White, radius = w * 0.39f, center = Offset(w * 0.50f, h * 0.60f))
    // Pastel bunny ears
    drawOval(Color(0xFFF6E7D8), topLeft = Offset(w * 0.26f, h * 0.07f), size = Size(w * 0.14f, h * 0.38f))
    drawOval(Color(0xFFF6E7D8), topLeft = Offset(w * 0.60f, h * 0.07f), size = Size(w * 0.14f, h * 0.38f))
    drawOval(Color(0xFFFFB8D0), topLeft = Offset(w * 0.295f, h * 0.14f), size = Size(w * 0.07f, h * 0.24f))
    drawOval(Color(0xFFFFB8D0), topLeft = Offset(w * 0.635f, h * 0.14f), size = Size(w * 0.07f, h * 0.24f))
    // Head
    drawCircle(Color(0xFFF6E7D8), radius = w * 0.32f, center = Offset(w * 0.50f, h * 0.60f))
    // Cool Y2K white-frame sunglasses (inspired by Image 4!)
    drawOval(Color.White, topLeft = Offset(w * 0.20f, h * 0.45f), size = Size(w * 0.28f, h * 0.20f))
    drawOval(Color.White, topLeft = Offset(w * 0.52f, h * 0.45f), size = Size(w * 0.28f, h * 0.20f))
    drawOval(Color(0xFF423A52), topLeft = Offset(w * 0.24f, h * 0.49f), size = Size(w * 0.20f, h * 0.12f))
    drawOval(Color(0xFF423A52), topLeft = Offset(w * 0.56f, h * 0.49f), size = Size(w * 0.20f, h * 0.12f))
    drawLine(Color.White, Offset(w * 0.46f, h * 0.55f), Offset(w * 0.54f, h * 0.55f), w * 0.05f)
    // Cute nose
    drawCircle(Color(0xFFFF88B5), radius = w * 0.04f, center = Offset(w * 0.50f, h * 0.70f))
}

private fun DrawScope.drawStrawberryBear() {
    val w = size.width
    val h = size.height
    drawWhiteBackingCircle(0.47f)
    // Red strawberry hood
    drawCircle(Color(0xFFE84A5F), radius = w * 0.39f, center = Offset(w * 0.50f, h * 0.54f))
    // Green strawberry leaf crown
    val leaves = Path().apply {
        moveTo(w * 0.28f, h * 0.24f)
        lineTo(w * 0.42f, h * 0.14f)
        lineTo(w * 0.50f, h * 0.24f)
        lineTo(w * 0.58f, h * 0.14f)
        lineTo(w * 0.72f, h * 0.24f)
        lineTo(w * 0.50f, h * 0.32f)
        close()
    }
    drawPath(leaves, Color(0xFF66C255))
    // Warm bear face inside hood
    drawCircle(Color(0xFFD99B66), radius = w * 0.25f, center = Offset(w * 0.50f, h * 0.57f))
    drawOval(Color(0xFFFFE5C8), topLeft = Offset(w * 0.38f, h * 0.56f), size = Size(w * 0.24f, h * 0.17f))
    drawCircle(Color(0xFF2D1E17), radius = w * 0.036f, center = Offset(w * 0.41f, h * 0.53f))
    drawCircle(Color(0xFF2D1E17), radius = w * 0.036f, center = Offset(w * 0.59f, h * 0.53f))
    drawCircle(Color(0xFF472C1E), radius = w * 0.035f, center = Offset(w * 0.50f, h * 0.61f))
    // Tiny seeds on hood
    drawCircle(Color(0xFFFFD97D), radius = w * 0.022f, center = Offset(w * 0.22f, h * 0.48f))
    drawCircle(Color(0xFFFFD97D), radius = w * 0.022f, center = Offset(w * 0.78f, h * 0.48f))
    drawCircle(Color(0xFFFFD97D), radius = w * 0.022f, center = Offset(w * 0.27f, h * 0.72f))
    drawCircle(Color(0xFFFFD97D), radius = w * 0.022f, center = Offset(w * 0.73f, h * 0.72f))
}

private fun DrawScope.drawBlackCat() {
    val w = size.width
    val h = size.height
    drawRoundRect(Color.White, topLeft = Offset(w * 0.14f, h * 0.08f), size = Size(w * 0.72f, h * 0.84f), cornerRadius = CornerRadius(w * 0.28f))
    // Sitting black kitty silhouette (inspired by Image 3!)
    drawOval(Color(0xFF1F2026), topLeft = Offset(w * 0.28f, h * 0.46f), size = Size(w * 0.44f, h * 0.40f))
    drawCircle(Color(0xFF1F2026), radius = w * 0.20f, center = Offset(w * 0.50f, h * 0.36f))
    val earL = Path().apply { moveTo(w * 0.32f, h * 0.30f); lineTo(w * 0.34f, h * 0.14f); lineTo(w * 0.46f, h * 0.22f); close() }
    val earR = Path().apply { moveTo(w * 0.68f, h * 0.30f); lineTo(w * 0.66f, h * 0.14f); lineTo(w * 0.54f, h * 0.22f); close() }
    drawPath(earL, Color(0xFF1F2026))
    drawPath(earR, Color(0xFF1F2026))
    // Big shiny eyes
    drawCircle(Color(0xFFFFF4A3), radius = w * 0.052f, center = Offset(w * 0.43f, h * 0.36f))
    drawCircle(Color(0xFFFFF4A3), radius = w * 0.052f, center = Offset(w * 0.57f, h * 0.36f))
    drawCircle(Color(0xFF1F2026), radius = w * 0.025f, center = Offset(w * 0.43f, h * 0.36f))
    drawCircle(Color(0xFF1F2026), radius = w * 0.025f, center = Offset(w * 0.57f, h * 0.36f))
    // Curled tail
    drawArc(Color(0xFF1F2026), startAngle = -30f, sweepAngle = 150f, useCenter = false, topLeft = Offset(w * 0.55f, h * 0.56f), size = Size(w * 0.24f, h * 0.26f), style = Stroke(w * 0.07f, cap = StrokeCap.Round))
}

private fun DrawScope.drawChromeHeart() {
    val w = size.width
    val h = size.height
    val outer = heartPath(w, h, 1.0f)
    val inner = heartPath(w, h, 0.80f)
    drawPath(outer, Color.White)
    drawPath(
        inner,
        Brush.linearGradient(
            listOf(Color(0xFFF3F6FA), Color(0xFF8C97A8), Color(0xFFE9EEF5), Color(0xFF566070)),
            start = Offset(0f, 0f),
            end = Offset(w, h),
        )
    )
    // Glossy specular shine
    drawOval(Color.White.copy(alpha = 0.7f), topLeft = Offset(w * 0.24f, h * 0.25f), size = Size(w * 0.16f, h * 0.10f))
}

private fun DrawScope.drawMusicNote() {
    val w = size.width
    val h = size.height
    drawWhiteBackingCircle(0.47f)
    val col = Color(0xFFFFD84D)
    val border = Color(0xFFCC9514)
    drawRoundRect(col, topLeft = Offset(w * 0.28f, h * 0.20f), size = Size(w * 0.44f, h * 0.14f), cornerRadius = CornerRadius(4f))
    drawRect(col, topLeft = Offset(w * 0.28f, h * 0.26f), size = Size(w * 0.11f, h * 0.44f))
    drawRect(col, topLeft = Offset(w * 0.61f, h * 0.26f), size = Size(w * 0.11f, h * 0.40f))
    drawOval(col, topLeft = Offset(w * 0.17f, h * 0.58f), size = Size(w * 0.24f, h * 0.18f))
    drawOval(col, topLeft = Offset(w * 0.50f, h * 0.54f), size = Size(w * 0.24f, h * 0.18f))
    drawOval(border, topLeft = Offset(w * 0.17f, h * 0.58f), size = Size(w * 0.24f, h * 0.18f), style = Stroke(w * 0.03f))
    drawOval(border, topLeft = Offset(w * 0.50f, h * 0.54f), size = Size(w * 0.24f, h * 0.18f), style = Stroke(w * 0.03f))
}

private fun DrawScope.drawCassette() {
    val w = size.width
    val h = size.height
    drawRoundRect(Color.White, topLeft = Offset(w * 0.04f, h * 0.16f), size = Size(w * 0.92f, h * 0.68f), cornerRadius = CornerRadius(w * 0.14f))
    drawRoundRect(Color(0xFF424A5E), topLeft = Offset(w * 0.11f, h * 0.23f), size = Size(w * 0.78f, h * 0.54f), cornerRadius = CornerRadius(w * 0.08f))
    // Pastel label strip
    drawRoundRect(Color(0xFFFFD6A5), topLeft = Offset(w * 0.17f, h * 0.29f), size = Size(w * 0.66f, h * 0.26f), cornerRadius = CornerRadius(w * 0.04f))
    drawRect(Color(0xFFFF758F), topLeft = Offset(w * 0.17f, h * 0.29f), size = Size(w * 0.66f, h * 0.07f))
    // Tape reels
    drawCircle(Color(0xFF282D3B), radius = w * 0.075f, center = Offset(w * 0.36f, h * 0.44f))
    drawCircle(Color(0xFF282D3B), radius = w * 0.075f, center = Offset(w * 0.64f, h * 0.44f))
    drawCircle(Color.White, radius = w * 0.03f, center = Offset(w * 0.36f, h * 0.44f))
    drawCircle(Color.White, radius = w * 0.03f, center = Offset(w * 0.64f, h * 0.44f))
    // Bottom trapezoid detail
    drawRoundRect(Color(0xFF2B303E), topLeft = Offset(w * 0.26f, h * 0.63f), size = Size(w * 0.48f, h * 0.12f), cornerRadius = CornerRadius(4f))
}

private fun DrawScope.drawBumblebee() {
    val w = size.width
    val h = size.height
    drawWhiteBackingCircle(0.46f)
    // Pastel wings
    drawOval(Color(0xFFCFF2FF), topLeft = Offset(w * 0.30f, h * 0.14f), size = Size(w * 0.22f, h * 0.28f))
    drawOval(Color(0xFFCFF2FF), topLeft = Offset(w * 0.48f, h * 0.14f), size = Size(w * 0.22f, h * 0.28f))
    // Chubby yellow body
    drawOval(Color(0xFFFFDF59), topLeft = Offset(w * 0.16f, h * 0.34f), size = Size(w * 0.68f, h * 0.46f))
    // Stripes
    drawRect(Color(0xFF47372E), topLeft = Offset(w * 0.42f, h * 0.35f), size = Size(w * 0.10f, h * 0.44f))
    drawRect(Color(0xFF47372E), topLeft = Offset(w * 0.60f, h * 0.37f), size = Size(w * 0.10f, h * 0.40f))
    // Cute eye & cheek
    drawCircle(Color(0xFF2E221B), radius = w * 0.04f, center = Offset(w * 0.28f, h * 0.54f))
    drawCircle(Color(0xFFFF9BB5), radius = w * 0.045f, center = Offset(w * 0.32f, h * 0.63f))
}

private fun DrawScope.drawCandy() {
    val w = size.width
    val h = size.height
    drawRoundRect(Color.White, topLeft = Offset(w * 0.04f, h * 0.18f), size = Size(w * 0.92f, h * 0.64f), cornerRadius = CornerRadius(w * 0.30f))
    // Wrapper tails
    val leftTail = Path().apply { moveTo(w * 0.30f, h * 0.50f); lineTo(w * 0.10f, h * 0.28f); lineTo(w * 0.10f, h * 0.72f); close() }
    val rightTail = Path().apply { moveTo(w * 0.70f, h * 0.50f); lineTo(w * 0.90f, h * 0.28f); lineTo(w * 0.90f, h * 0.72f); close() }
    drawPath(leftTail, Color(0xFFB388FF))
    drawPath(rightTail, Color(0xFFB388FF))
    // Center pastel oval
    drawOval(
        Brush.linearGradient(listOf(Color(0xFF9EDBFF), Color(0xFFD3A8FF), Color(0xFFFFA8D8))),
        topLeft = Offset(w * 0.24f, h * 0.26f),
        size = Size(w * 0.52f, h * 0.48f),
    )
    // Sparkle dots
    drawCircle(Color.White, radius = w * 0.045f, center = Offset(w * 0.42f, h * 0.44f))
    drawCircle(Color(0xFFFFEB75), radius = w * 0.04f, center = Offset(w * 0.58f, h * 0.54f))
}

private fun DrawScope.drawDonut() {
    val w = size.width
    val h = size.height
    drawWhiteBackingCircle(0.47f)
    // Dough ring
    drawCircle(Color(0xFFEBB678), radius = w * 0.38f, center = center)
    // Pink strawberry frosting
    drawCircle(Color(0xFFFF85B8), radius = w * 0.33f, center = center)
    // Center hole
    drawCircle(Color.White, radius = w * 0.13f, center = center)
    // Rainbow sprinkles
    drawCircle(Color(0xFFFFEB66), radius = w * 0.03f, center = Offset(w * 0.34f, h * 0.32f))
    drawCircle(Color(0xFF7BE0FF), radius = w * 0.03f, center = Offset(w * 0.66f, h * 0.34f))
    drawCircle(Color(0xFF9BFF85), radius = w * 0.03f, center = Offset(w * 0.68f, h * 0.64f))
    drawCircle(Color.White, radius = w * 0.03f, center = Offset(w * 0.32f, h * 0.66f))
    drawCircle(Color(0xFFFFD166), radius = w * 0.028f, center = Offset(w * 0.50f, h * 0.24f))
}

private fun DrawScope.drawPinkFlower() {
    val w = size.width
    val h = size.height
    drawWhiteBackingCircle(0.47f)
    val petalR = w * 0.16f
    val dist = w * 0.21f
    for (i in 0 until 6) {
        val angle = (i * 60.0) * PI / 180.0
        val px = center.x + (cos(angle) * dist).toFloat()
        val py = center.y + (sin(angle) * dist).toFloat()
        drawCircle(Color(0xFFFF7CB8), radius = petalR, center = Offset(px, py))
    }
    drawCircle(Color(0xFFFFDF59), radius = w * 0.16f, center = center)
    drawCircle(Color(0xFF423228), radius = w * 0.025f, center = Offset(w * 0.45f, h * 0.49f))
    drawCircle(Color(0xFF423228), radius = w * 0.025f, center = Offset(w * 0.55f, h * 0.49f))
}

private fun DrawScope.drawSparkles() {
    val w = size.width
    val h = size.height
    val big = fourPointStarPath(Offset(w * 0.45f, h * 0.50f), w * 0.38f, w * 0.11f)
    val bigBorder = fourPointStarPath(Offset(w * 0.45f, h * 0.50f), w * 0.45f, w * 0.16f)
    drawPath(bigBorder, Color.White)
    drawPath(
        big,
        Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFF8BE2FF), Color(0xFFD5A8FF)))
    )
    val small = fourPointStarPath(Offset(w * 0.78f, h * 0.26f), w * 0.16f, w * 0.05f)
    drawPath(small, Color.White)
    drawPath(fourPointStarPath(Offset(w * 0.78f, h * 0.26f), w * 0.12f, w * 0.035f), Color(0xFFFFE066))
}

private fun DrawScope.drawRibbonBow() {
    val w = size.width
    val h = size.height
    drawRoundRect(Color.White, topLeft = Offset(w * 0.05f, h * 0.16f), size = Size(w * 0.90f, h * 0.68f), cornerRadius = CornerRadius(w * 0.28f))
    drawOval(Color(0xFFFF7EB6), topLeft = Offset(w * 0.12f, h * 0.24f), size = Size(w * 0.36f, h * 0.42f))
    drawOval(Color(0xFFFF7EB6), topLeft = Offset(w * 0.52f, h * 0.24f), size = Size(w * 0.36f, h * 0.42f))
    drawOval(Color(0xFFFFB8D9), topLeft = Offset(w * 0.20f, h * 0.34f), size = Size(w * 0.18f, h * 0.20f))
    drawOval(Color(0xFFFFB8D9), topLeft = Offset(w * 0.62f, h * 0.34f), size = Size(w * 0.18f, h * 0.20f))
    drawCircle(Color(0xFFE8438E), radius = w * 0.11f, center = Offset(w * 0.50f, h * 0.46f))
    // Ribbon tails
    drawLine(Color(0xFFFF7EB6), Offset(w * 0.45f, h * 0.54f), Offset(w * 0.32f, h * 0.78f), w * 0.09f, cap = StrokeCap.Round)
    drawLine(Color(0xFFFF7EB6), Offset(w * 0.55f, h * 0.54f), Offset(w * 0.68f, h * 0.78f), w * 0.09f, cap = StrokeCap.Round)
}

private fun DrawScope.drawHappyStar() {
    val outer = starPath(center, size.minDimension * 0.48f, size.minDimension * 0.26f, 5)
    val inner = starPath(center, size.minDimension * 0.40f, size.minDimension * 0.21f, 5)
    drawPath(outer, Color.White)
    drawPath(
        inner,
        Brush.verticalGradient(listOf(Color(0xFFFFF08A), Color(0xFFFFC93C)))
    )
    drawCircle(Color(0xFF3A2B1D), radius = size.width * 0.036f, center = Offset(size.width * 0.43f, size.height * 0.50f))
    drawCircle(Color(0xFF3A2B1D), radius = size.width * 0.036f, center = Offset(size.width * 0.57f, size.height * 0.50f))
    drawCircle(Color(0xFFFF8AA8), radius = size.width * 0.042f, center = Offset(size.width * 0.36f, size.height * 0.56f))
    drawCircle(Color(0xFFFF8AA8), radius = size.width * 0.042f, center = Offset(size.width * 0.64f, size.height * 0.56f))
}

private fun starPath(center: Offset, outerR: Float, innerR: Float, points: Int): Path {
    val path = Path()
    val total = points * 2
    for (i in 0 until total) {
        val r = if (i % 2 == 0) outerR else innerR
        val angle = (-90.0 + i * (360.0 / total)) * PI / 180.0
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private fun fourPointStarPath(center: Offset, outerR: Float, innerR: Float): Path {
    return starPath(center, outerR, innerR, 4)
}

private fun heartPath(w: Float, h: Float, scale: Float): Path {
    val ox = w * (1f - scale) / 2f
    val oy = h * (1f - scale) / 2f
    val sw = w * scale
    val sh = h * scale
    return Path().apply {
        moveTo(ox + sw * 0.50f, oy + sh * 0.88f)
        cubicTo(
            ox + sw * 0.05f, oy + sh * 0.58f,
            ox + sw * 0.05f, oy + sh * 0.16f,
            ox + sw * 0.32f, oy + sh * 0.16f,
        )
        cubicTo(
            ox + sw * 0.44f, oy + sh * 0.16f,
            ox + sw * 0.50f, oy + sh * 0.28f,
            ox + sw * 0.50f, oy + sh * 0.32f,
        )
        cubicTo(
            ox + sw * 0.50f, oy + sh * 0.28f,
            ox + sw * 0.56f, oy + sh * 0.16f,
            ox + sw * 0.68f, oy + sh * 0.16f,
        )
        cubicTo(
            ox + sw * 0.95f, oy + sh * 0.16f,
            ox + sw * 0.95f, oy + sh * 0.58f,
            ox + sw * 0.50f, oy + sh * 0.88f,
        )
        close()
    }
}
