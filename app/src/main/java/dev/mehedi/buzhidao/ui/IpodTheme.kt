package dev.mehedi.buzhidao.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import dev.mehedi.buzhidao.system.ChassisFinish

data class ChassisPalette(
    val bodyTop: Color,
    val bodyBottom: Color,
    val bezelOuter: Color,
    val bezelInner: Color,
    val wheelBg: Color,
    val wheelBorder: Color,
    val wheelText: Color,
    val wheelPressed: Color,
    val centerTop: Color,
    val centerBottom: Color,
    val centerBorder: Color,
)

object IpodColors {
    val TitleBarTop = Color(0xFFF9FAFC)
    val TitleBarMid = Color(0xFFE4E8EF)
    val TitleBarBottom = Color(0xFFCFD5DF)
    val TitleBarBorder = Color(0xFF9BA3B0)
    val TitleText = Color(0xFF14171F)

    val HighlightTop = Color(0xFF66B2FF)
    val HighlightMid = Color(0xFF287DF0)
    val HighlightBottom = Color(0xFF185EC9)

    val ProgressTrackTop = Color(0xFFD5DAE2)
    val ProgressTrackBottom = Color(0xFFECEFF4)
    val ProgressFillTop = Color(0xFF7AC0FF)
    val ProgressFillMid = Color(0xFF2E85F5)
    val ProgressFillBottom = Color(0xFF1A62CB)

    val BatteryGreenTop = Color(0xFF9BE665)
    val BatteryGreenBottom = Color(0xFF4CA822)
    val BatteryLowTop = Color(0xFFFF7A6B)
    val BatteryLowBottom = Color(0xFFD13224)

    val LcdBackground = Color(0xFFFFFFFF)
    val Divider = Color(0xFFE2E6EC)
    val SecondaryText = Color(0xFF5D6574)
    val PrimaryText = Color(0xFF12151C)
    val PreviewBgTop = Color(0xFF1B1F29)
    val PreviewBgBottom = Color(0xFF0E1117)

    val HighlightBrush = Brush.verticalGradient(
        colors = listOf(HighlightTop, HighlightMid, HighlightBottom)
    )

    val TitleBarBrush = Brush.verticalGradient(
        colors = listOf(TitleBarTop, TitleBarMid, TitleBarBottom)
    )

    val ProgressFillBrush = Brush.verticalGradient(
        colors = listOf(ProgressFillTop, ProgressFillMid, ProgressFillBottom)
    )

    val ProgressTrackBrush = Brush.verticalGradient(
        colors = listOf(ProgressTrackTop, ProgressTrackBottom)
    )

    fun paletteFor(finish: ChassisFinish): ChassisPalette = when (finish) {
        ChassisFinish.SILVER -> ChassisPalette(
            bodyTop = Color(0xFFECEEF2),
            bodyBottom = Color(0xFFD1D5DC),
            bezelOuter = Color(0xFF1F2229),
            bezelInner = Color(0xFF0A0C10),
            wheelBg = Color(0xFFFAFAFC),
            wheelBorder = Color(0xFFB5BCC7),
            wheelText = Color(0xFF7A828F),
            wheelPressed = Color(0xFFE6EAF0),
            centerTop = Color(0xFFE4E7EC),
            centerBottom = Color(0xFFCFD4DC),
            centerBorder = Color(0xFFB1B8C4),
        )

        ChassisFinish.BLACK -> ChassisPalette(
            bodyTop = Color(0xFF2B2E36),
            bodyBottom = Color(0xFF181A20),
            bezelOuter = Color(0xFF101216),
            bezelInner = Color(0xFF050608),
            wheelBg = Color(0xFF22252C),
            wheelBorder = Color(0xFF3A3F4A),
            wheelText = Color(0xFFB8C0CE),
            wheelPressed = Color(0xFF30343E),
            centerTop = Color(0xFF2C3039),
            centerBottom = Color(0xFF1B1E24),
            centerBorder = Color(0xFF424854),
        )
    }
}
