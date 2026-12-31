package dev.mehedi.buzhidao.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import dev.mehedi.buzhidao.system.ChassisFinish

data class ChassisPalette(
    val bodyEdge: Color,
    val bodyMid: Color,
    val bodyHighlight: Color,
    val bodyBottomShade: Color,
    val bezelOuter: Color,
    val bezelInner: Color,
    val wheelBg: Color,
    val wheelBorder: Color,
    val wheelText: Color,
    val wheelPressed: Color,
    val centerTop: Color,
    val centerBottom: Color,
    val centerBorder: Color,
    val accent: Color,
) {
    /** Horizontal cylindrical brushed-aluminum gradient like real anodized iPod Nano/Mini/Classic. */
    val bodyHorizontalBrush: Brush
        get() = Brush.horizontalGradient(
            0.00f to bodyEdge,
            0.14f to bodyMid,
            0.46f to bodyHighlight,
            0.86f to bodyMid,
            1.00f to bodyEdge,
        )

    /** Subtle top-to-bottom lighting overlay for metallic depth. */
    val bodyVerticalSheenBrush: Brush
        get() = Brush.verticalGradient(
            0.00f to Color.White.copy(alpha = 0.14f),
            0.35f to Color.Transparent,
            1.00f to bodyBottomShade.copy(alpha = 0.24f),
        )
}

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
            bodyEdge = Color(0xFFC5CAD3),
            bodyMid = Color(0xFFDFE3EA),
            bodyHighlight = Color(0xFFF1F3F7),
            bodyBottomShade = Color(0xFF7C8492),
            bezelOuter = Color(0xFF1F2229),
            bezelInner = Color(0xFF0A0C10),
            wheelBg = Color(0xFFFAFAFC),
            wheelBorder = Color(0xFFB5BCC7),
            wheelText = Color(0xFF7A828F),
            wheelPressed = Color(0xFFE6EAF0),
            centerTop = Color(0xFFE6E9EF),
            centerBottom = Color(0xFFCCD1DA),
            centerBorder = Color(0xFFAEB5C2),
            accent = Color(0xFF287DF0),
        )

        ChassisFinish.COSMIC_ORANGE -> ChassisPalette(
            // Anodized Cosmic Orange matching the vibrant orange iPhone Pro titanium/aluminum finish
            bodyEdge = Color(0xFFC4460D),
            bodyMid = Color(0xFFE9621C),
            bodyHighlight = Color(0xFFFF8638),
            bodyBottomShade = Color(0xFF6B2004),
            bezelOuter = Color(0xFF1E1714),
            bezelInner = Color(0xFF0A0807),
            wheelBg = Color(0xFFFCFBF9),
            wheelBorder = Color(0xFFC8541A),
            wheelText = Color(0xFF8C6E5D),
            wheelPressed = Color(0xFFF1E8E2),
            centerTop = Color(0xFFF87A2E),
            centerBottom = Color(0xFFD55112),
            centerBorder = Color(0xFFB8420C),
            accent = Color(0xFFE9621C),
        )

        ChassisFinish.HOT_PINK -> ChassisPalette(
            // Iconic iPod Nano anodized magenta / hot pink
            bodyEdge = Color(0xFF941B66),
            bodyMid = Color(0xFFC9328E),
            bodyHighlight = Color(0xFFE85BB0),
            bodyBottomShade = Color(0xFF540A38),
            bezelOuter = Color(0xFF22151D),
            bezelInner = Color(0xFF0B0709),
            wheelBg = Color(0xFFFCFAFB),
            wheelBorder = Color(0xFFAE2879),
            wheelText = Color(0xFF8A6F80),
            wheelPressed = Color(0xFFF2E6EE),
            centerTop = Color(0xFFDF4BA4),
            centerBottom = Color(0xFFB4247B),
            centerBorder = Color(0xFF961A64),
            accent = Color(0xFFC9328E),
        )

        ChassisFinish.LIME_GREEN -> ChassisPalette(
            // Iconic iPod Nano anodized olive-lime / brat green
            bodyEdge = Color(0xFF627A0E),
            bodyMid = Color(0xFF8FB01C),
            bodyHighlight = Color(0xFFB5D638),
            bodyBottomShade = Color(0xFF354505),
            bezelOuter = Color(0xFF1A1F12),
            bezelInner = Color(0xFF080A06),
            wheelBg = Color(0xFFFBFCF8),
            wheelBorder = Color(0xFF779415),
            wheelText = Color(0xFF737D5D),
            wheelPressed = Color(0xFFEBF0E1),
            centerTop = Color(0xFFA7C82C),
            centerBottom = Color(0xFF7C9B14),
            centerBorder = Color(0xFF647F0E),
            accent = Color(0xFF82A314),
        )

        ChassisFinish.ELECTRIC_BLUE -> ChassisPalette(
            // Classic iPod Nano/Mini anodized ocean cyan-blue
            bodyEdge = Color(0xFF15639E),
            bodyMid = Color(0xFF288FD9),
            bodyHighlight = Color(0xFF57B8FA),
            bodyBottomShade = Color(0xFF083961),
            bezelOuter = Color(0xFF141D26),
            bezelInner = Color(0xFF070A0E),
            wheelBg = Color(0xFFFAFBFD),
            wheelBorder = Color(0xFF1E7BC0),
            wheelText = Color(0xFF6B7D8C),
            wheelPressed = Color(0xFFE5EEF5),
            centerTop = Color(0xFF47ACF2),
            centerBottom = Color(0xFF1D7EC7),
            centerBorder = Color(0xFF1465A3),
            accent = Color(0xFF288FD9),
        )

        ChassisFinish.PRODUCT_RED -> ChassisPalette(
            // Anodized (PRODUCT)RED iPod Classic/Nano
            bodyEdge = Color(0xFF91121D),
            bodyMid = Color(0xFFCC2332),
            bodyHighlight = Color(0xFFED4A57),
            bodyBottomShade = Color(0xFF52070D),
            bezelOuter = Color(0xFF211415),
            bezelInner = Color(0xFF0A0607),
            wheelBg = Color(0xFFFCFAFA),
            wheelBorder = Color(0xFFAD1B28),
            wheelText = Color(0xFF876C6E),
            wheelPressed = Color(0xFFF3E6E7),
            centerTop = Color(0xFFE33D4B),
            centerBottom = Color(0xFFB51B28),
            centerBorder = Color(0xFF94131E),
            accent = Color(0xFFCC2332),
        )

        ChassisFinish.LAVENDER -> ChassisPalette(
            // Pastel anodized lavender purple
            bodyEdge = Color(0xFF7251B0),
            bodyMid = Color(0xFF9B78DB),
            bodyHighlight = Color(0xFFC1A4F5),
            bodyBottomShade = Color(0xFF3E2869),
            bezelOuter = Color(0xFF1C1724),
            bezelInner = Color(0xFF09070D),
            wheelBg = Color(0xFFFBF9FD),
            wheelBorder = Color(0xFF8562C4),
            wheelText = Color(0xFF7B708F),
            wheelPressed = Color(0xFFEDE8F5),
            centerTop = Color(0xFFB595EE),
            centerBottom = Color(0xFF8A67C9),
            centerBorder = Color(0xFF704FAF),
            accent = Color(0xFF9B78DB),
        )

        ChassisFinish.CHAMPAGNE_GOLD -> ChassisPalette(
            // Classic iPod Mini anodized champagne gold
            bodyEdge = Color(0xFFA88943),
            bodyMid = Color(0xFFD2B269),
            bodyHighlight = Color(0xFFEED392),
            bodyBottomShade = Color(0xFF614C1D),
            bezelOuter = Color(0xFF211D15),
            bezelInner = Color(0xFF0A0906),
            wheelBg = Color(0xFFFCFBF8),
            wheelBorder = Color(0xFFB89951),
            wheelText = Color(0xFF857B66),
            wheelPressed = Color(0xFFF2ECE0),
            centerTop = Color(0xFFE5C882),
            centerBottom = Color(0xFFC1A057),
            centerBorder = Color(0xFFA38540),
            accent = Color(0xFFC6A456),
        )

        ChassisFinish.BLACK -> ChassisPalette(
            bodyEdge = Color(0xFF181A20),
            bodyMid = Color(0xFF262A33),
            bodyHighlight = Color(0xFF363C47),
            bodyBottomShade = Color(0xFF0A0B0E),
            bezelOuter = Color(0xFF101216),
            bezelInner = Color(0xFF050608),
            wheelBg = Color(0xFF22252C),
            wheelBorder = Color(0xFF3A3F4A),
            wheelText = Color(0xFFB8C0CE),
            wheelPressed = Color(0xFF30343E),
            centerTop = Color(0xFF303540),
            centerBottom = Color(0xFF1B1E24),
            centerBorder = Color(0xFF454C59),
            accent = Color(0xFF4EA2FF),
        )
    }
}
