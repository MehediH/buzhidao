package dev.mehedi.buzhidao.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

enum class WheelZone {
    NONE,
    CENTER,
    MENU,
    PREV,
    NEXT,
    PLAY_PAUSE,
}

@Composable
fun ClickWheel(
    palette: ChassisPalette,
    degreesPerTick: Float,
    onScrollStep: (Int) -> Unit,
    onCenterClick: () -> Unit,
    onMenuClick: () -> Unit,
    onMenuLongPress: () -> Unit,
    onNextClick: () -> Unit,
    onPrevClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = 252.dp,
) {
    val currentDegreesPerTick by rememberUpdatedState(degreesPerTick)
    val currentOnScrollStep by rememberUpdatedState(onScrollStep)
    val currentOnCenterClick by rememberUpdatedState(onCenterClick)
    val currentOnMenuClick by rememberUpdatedState(onMenuClick)
    val currentOnMenuLongPress by rememberUpdatedState(onMenuLongPress)
    val currentOnNextClick by rememberUpdatedState(onNextClick)
    val currentOnPrevClick by rememberUpdatedState(onPrevClick)
    val currentOnPlayPauseClick by rememberUpdatedState(onPlayPauseClick)

    var pressedZone by remember { mutableStateOf(WheelZone.NONE) }

    val centerDiameter = diameter * 0.37f

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(diameter)
            .shadow(elevation = 6.dp, shape = CircleShape, clip = false)
            .clip(CircleShape)
            .background(if (pressedZone != WheelZone.NONE && pressedZone != WheelZone.CENTER) palette.wheelPressed else palette.wheelBg)
            .border(width = 1.5.dp, color = palette.wheelBorder, shape = CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val outerR = minOf(cx, cy)
                    val innerR = outerR * 0.37f

                    fun classifyZone(pos: Offset): WheelZone {
                        val dx = pos.x - cx
                        val dy = pos.y - cy
                        val r = hypot(dx, dy)
                        if (r <= innerR) return WheelZone.CENTER
                        if (r > outerR * 1.05f) return WheelZone.NONE
                        val deg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI)
                        return when {
                            deg in -135.0..-45.0 -> WheelZone.MENU
                            deg in -45.0..45.0 -> WheelZone.NEXT
                            deg in 45.0..135.0 -> WheelZone.PLAY_PAUSE
                            else -> WheelZone.PREV
                        }
                    }

                    val initialZone = classifyZone(down.position)
                    pressedZone = initialZone
                    val downTime = System.currentTimeMillis()
                    var prevAngleDeg = atan2(
                        (down.position.y - cy).toDouble(),
                        (down.position.x - cx).toDouble()
                    ) * 180.0 / PI
                    var accumDeg = 0.0
                    var totalAbsDeg = 0.0
                    var didScroll = false
                    var lastPos = down.position

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        lastPos = change.position
                        if (initialZone != WheelZone.CENTER) {
                            val dx = change.position.x - cx
                            val dy = change.position.y - cy
                            val r = hypot(dx, dy)
                            if (r > innerR * 0.72f) {
                                val curAngleDeg = atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI
                                var delta = curAngleDeg - prevAngleDeg
                                if (delta > 180.0) delta -= 360.0
                                if (delta < -180.0) delta += 360.0
                                prevAngleDeg = curAngleDeg
                                accumDeg += delta
                                totalAbsDeg += abs(delta)

                                val stepThreshold = currentDegreesPerTick.toDouble().coerceAtLeast(8.0)
                                while (accumDeg >= stepThreshold) {
                                    accumDeg -= stepThreshold
                                    didScroll = true
                                    currentOnScrollStep(1)
                                }
                                while (accumDeg <= -stepThreshold) {
                                    accumDeg += stepThreshold
                                    didScroll = true
                                    currentOnScrollStep(-1)
                                }
                            }
                        }
                        change.consume()
                    }

                    val heldMs = System.currentTimeMillis() - downTime
                    val releaseZone = classifyZone(lastPos)
                    pressedZone = WheelZone.NONE

                    if (!didScroll && totalAbsDeg < 12.0) {
                        when (initialZone) {
                            WheelZone.CENTER -> if (releaseZone == WheelZone.CENTER) currentOnCenterClick()
                            WheelZone.MENU -> {
                                if (heldMs >= 850L) currentOnMenuLongPress() else currentOnMenuClick()
                            }
                            WheelZone.NEXT -> currentOnNextClick()
                            WheelZone.PREV -> currentOnPrevClick()
                            WheelZone.PLAY_PAUSE -> currentOnPlayPauseClick()
                            WheelZone.NONE -> Unit
                        }
                    }
                }
            }
    ) {
        // Subtle radial highlight ring on the click wheel
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.05f)),
                    center = center,
                    radius = size.minDimension / 2f,
                )
            )
        }

        // Top: MENU
        Text(
            text = "MENU",
            color = palette.wheelText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 18.dp),
        )

        // Left: Previous
        Text(
            text = "◀◀",
            color = palette.wheelText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 18.dp),
        )

        // Right: Next
        Text(
            text = "▶▶",
            color = palette.wheelText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 18.dp),
        )

        // Bottom: Play / Pause
        Text(
            text = "▶ ❚❚",
            color = palette.wheelText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp),
        )

        // Center Select Button
        Box(
            modifier = Modifier
                .size(centerDiameter)
                .clip(CircleShape)
                .background(
                    brush = if (pressedZone == WheelZone.CENTER) {
                        Brush.verticalGradient(listOf(palette.centerBottom, palette.centerTop))
                    } else {
                        Brush.verticalGradient(listOf(palette.centerTop, palette.centerBottom))
                    }
                )
                .border(width = 1.2.dp, color = palette.centerBorder, shape = CircleShape)
        )
    }
}
