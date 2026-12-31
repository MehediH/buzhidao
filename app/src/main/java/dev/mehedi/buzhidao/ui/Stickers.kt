package dev.mehedi.buzhidao.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.mehedi.buzhidao.system.PlacedSticker
import dev.mehedi.buzhidao.system.StickerKind
import kotlin.math.roundToInt

/**
 * Renders real photographed / flatbed-scanned Y2K stickers and charms over the iPod chassis.
 * Non-interactive in normal playback mode so they never block Click Wheel touches.
 * Draggable & selectable in Sticker Editor mode.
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
            val centerX = sticker.xFraction * widthPx
            val centerY = sticker.yFraction * heightPx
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
                                            curX = (curX + dragAmount.x / widthPx).coerceIn(0.05f, 0.95f)
                                            curY = (curY + dragAmount.y / heightPx).coerceIn(0.08f, 0.96f)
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
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                ) {
                    DieCutStickerGraphic(kind = kind, size = 40.dp)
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

@Composable
fun DieCutStickerGraphic(
    kind: StickerKind,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(id = kind.drawableRes),
        contentDescription = kind.label,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size),
    )
}
