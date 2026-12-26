package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Biblioteca autoral de símbolos em traço fino arredondado inspirados em SF Symbols.
 * Grade unificada 24x24, pontas e junções arredondadas, sem clichês genéricos.
 */
object RunsSymbols {
    private fun symbol(
        name: String,
        strokeWidth: Float = 1.75f,
        builder: ImageVector.Builder.(Float) -> Unit
    ): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            builder(strokeWidth)
        }.build()
    }

    private fun ImageVector.Builder.strokePath(
        strokeWidth: Float,
        block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit
    ) {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block
        )
    }

    private fun ImageVector.Builder.fillDot(cx: Float, cy: Float, r: Float) {
        path(fill = SolidColor(Color.Black)) {
            moveTo(cx + r, cy)
            arcTo(r, r, 0f, false, true, cx - r, cy)
            arcTo(r, r, 0f, false, true, cx + r, cy)
            close()
        }
    }

    // ---- Barra Inferior (Regular + Semibold ao selecionar) ----
    val Home = buildHome(1.75f)
    val HomeBold = buildHome(2.25f)
    private fun buildHome(sw: Float) = symbol("RunsHome_$sw", sw) {
        strokePath(it) {
            moveTo(4f, 11.2f)
            lineTo(12f, 4.4f)
            lineTo(20f, 11.2f)
            moveTo(6.2f, 10.2f)
            lineTo(6.2f, 18.8f)
            arcTo(1.8f, 1.8f, 0f, false, false, 8f, 20.6f)
            lineTo(16f, 20.6f)
            arcTo(1.8f, 1.8f, 0f, false, false, 17.8f, 18.8f)
            lineTo(17.8f, 10.2f)
        }
    }

    val ShieldHex = buildShieldHex(1.75f)
    val ShieldHexBold = buildShieldHex(2.25f)
    private fun buildShieldHex(sw: Float) = symbol("RunsShieldHex_$sw", sw) {
        strokePath(it) {
            moveTo(12f, 3.2f)
            lineTo(19.2f, 7.2f)
            lineTo(19.2f, 15.8f)
            lineTo(12f, 20.6f)
            lineTo(4.8f, 15.8f)
            lineTo(4.8f, 7.2f)
            close()
        }
        strokePath(it) {
            moveTo(12f, 9.2f)
            arcTo(2.7f, 2.7f, 0f, true, false, 12f, 14.6f)
            arcTo(2.7f, 2.7f, 0f, true, false, 12f, 9.2f)
        }
    }

    val HabitRing = buildHabitRing(1.75f)
    val HabitRingBold = buildHabitRing(2.25f)
    private fun buildHabitRing(sw: Float) = symbol("RunsHabitRing_$sw", sw) {
        strokePath(it) {
            moveTo(12f, 3.8f)
            arcTo(8.2f, 8.2f, 0f, true, false, 20.2f, 12f)
            moveTo(8.8f, 12.2f)
            lineTo(11.3f, 14.8f)
            lineTo(19.4f, 6.2f)
        }
    }

    val ProgressBars = buildProgressBars(1.75f)
    val ProgressBarsBold = buildProgressBars(2.25f)
    private fun buildProgressBars(sw: Float) = symbol("RunsProgressBars_$sw", sw) {
        strokePath(it) {
            moveTo(6.2f, 19.6f)
            lineTo(6.2f, 13.4f)
            moveTo(12f, 19.6f)
            lineTo(12f, 5.4f)
            moveTo(17.8f, 19.6f)
            lineTo(17.8f, 9.8f)
        }
    }

    val Sliders = buildSliders(1.75f)
    val SlidersBold = buildSliders(2.25f)
    private fun buildSliders(sw: Float) = symbol("RunsSliders_$sw", sw) {
        strokePath(it) {
            moveTo(4f, 7f); lineTo(7.5f, 7f)
            moveTo(12.5f, 7f); lineTo(20f, 7f)
            moveTo(12.5f, 7f); arcTo(2.4f, 2.4f, 0f, true, true, 7.7f, 7f)
            arcTo(2.4f, 2.4f, 0f, true, true, 12.5f, 7f)

            moveTo(4f, 12.2f); lineTo(12.5f, 12.2f)
            moveTo(17.5f, 12.2f); lineTo(20f, 12.2f)
            moveTo(17.5f, 12.2f); arcTo(2.4f, 2.4f, 0f, true, true, 12.7f, 12.2f)
            arcTo(2.4f, 2.4f, 0f, true, true, 17.5f, 12.2f)

            moveTo(4f, 17.4f); lineTo(6.5f, 17.4f)
            moveTo(11.5f, 17.4f); lineTo(20f, 17.4f)
            moveTo(11.5f, 17.4f); arcTo(2.4f, 2.4f, 0f, true, true, 6.7f, 17.4f)
            arcTo(2.4f, 2.4f, 0f, true, true, 11.5f, 17.4f)
        }
    }

    // ---- Botão Circular Contextual ----
    val BubbleLines = symbol("RunsBubbleLines", 1.85f) {
        strokePath(it) {
            moveTo(6.5f, 18.8f)
            lineTo(3.8f, 20.2f)
            lineTo(4.7f, 16.5f)
            arcTo(8.2f, 7.4f, 0f, true, true, 12f, 19.2f)
            close()
            moveTo(8.8f, 10.6f); lineTo(15.2f, 10.6f)
            moveTo(8.8f, 13.8f); lineTo(13.2f, 13.8f)
        }
    }

    val PulseWave = symbol("RunsPulseWave", 1.9f) {
        strokePath(it) {
            moveTo(3.2f, 12f)
            lineTo(7.2f, 12f)
            lineTo(9.8f, 6.2f)
            lineTo(13.6f, 17.8f)
            lineTo(16.6f, 12f)
            lineTo(20.8f, 12f)
        }
    }

    val PlusThin = symbol("RunsPlusThin", 2.0f) {
        strokePath(it) {
            moveTo(12f, 5.2f); lineTo(12f, 18.8f)
            moveTo(5.2f, 12f); lineTo(18.8f, 12f)
        }
    }

    val SyncWaves = symbol("RunsSyncWaves", 1.8f) {
        strokePath(it) {
            moveTo(4.8f, 12f)
            arcTo(7.2f, 7.2f, 0f, false, true, 17.4f, 7.3f)
            moveTo(17.8f, 4.4f); lineTo(17.6f, 7.8f); lineTo(14.2f, 7.6f)
            moveTo(19.2f, 12f)
            arcTo(7.2f, 7.2f, 0f, false, true, 6.6f, 16.7f)
            moveTo(6.2f, 19.6f); lineTo(6.4f, 16.2f); lineTo(9.8f, 16.4f)
        }
    }

    // ---- Início (zero duplicatas com barra inferior ou botão circular) ----
    val ChatCore = symbol("RunsChatCore") {
        strokePath(it) {
            moveTo(12f, 4.2f)
            arcTo(7.6f, 7.2f, 0f, false, true, 19.6f, 11.4f)
            arcTo(7.6f, 7.2f, 0f, false, true, 12f, 18.6f)
            lineTo(7.2f, 18.6f)
            lineTo(4.2f, 20.6f)
            lineTo(5.1f, 16.2f)
            arcTo(7.6f, 7.2f, 0f, false, true, 4.4f, 11.4f)
            arcTo(7.6f, 7.2f, 0f, false, true, 12f, 4.2f)
        }
        fillDot(12f, 11.4f, 1.8f)
    }

    val DialogWaves = symbol("RunsDialogWaves") {
        strokePath(it) {
            moveTo(7.2f, 9.6f); arcTo(5.4f, 5.4f, 0f, false, true, 16.8f, 9.6f)
            moveTo(9.4f, 12.6f); arcTo(3f, 3f, 0f, false, true, 14.6f, 12.6f)
        }
        fillDot(12f, 15.8f, 1.4f)
    }

    val Chronograph = symbol("RunsChronograph") {
        strokePath(it) {
            moveTo(9.5f, 3.2f); lineTo(14.5f, 3.2f)
            moveTo(12f, 3.2f); lineTo(12f, 5.4f)
            moveTo(12f, 5.4f)
            arcTo(7.4f, 7.4f, 0f, true, false, 12f, 20.2f)
            arcTo(7.4f, 7.4f, 0f, true, false, 12f, 5.4f)
            moveTo(12f, 12.8f); lineTo(15.2f, 9.8f)
        }
    }

    val StopSquare = symbol("RunsStopSquare") {
        strokePath(it) {
            moveTo(7.5f, 6.5f)
            lineTo(16.5f, 6.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 18f, 8f)
            lineTo(18f, 16f)
            arcTo(1.5f, 1.5f, 0f, false, true, 16.5f, 17.5f)
            lineTo(7.5f, 17.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 6f, 16f)
            lineTo(6f, 8f)
            arcTo(1.5f, 1.5f, 0f, false, true, 7.5f, 6.5f)
        }
    }

    val LockArch = symbol("RunsLockArch") {
        strokePath(it) {
            moveTo(8.2f, 10.6f)
            lineTo(8.2f, 7.8f)
            arcTo(3.8f, 3.8f, 0f, false, true, 15.8f, 7.8f)
            lineTo(15.8f, 10.6f)
            moveTo(6.6f, 10.6f)
            lineTo(17.4f, 10.6f)
            arcTo(1.8f, 1.8f, 0f, false, true, 19.2f, 12.4f)
            lineTo(19.2f, 18.6f)
            arcTo(1.8f, 1.8f, 0f, false, true, 17.4f, 20.4f)
            lineTo(6.6f, 20.4f)
            arcTo(1.8f, 1.8f, 0f, false, true, 4.8f, 18.6f)
            lineTo(4.8f, 12.4f)
            arcTo(1.8f, 1.8f, 0f, false, true, 6.6f, 10.6f)
        }
        fillDot(12f, 15.4f, 1.2f)
    }

    val FlagSlanted = symbol("RunsFlagSlanted") {
        strokePath(it) {
            moveTo(6.2f, 20.4f); lineTo(6.2f, 4.4f)
            moveTo(6.2f, 5.2f)
            lineTo(17.8f, 6.8f)
            lineTo(14.8f, 10.6f)
            lineTo(18.2f, 13.8f)
            lineTo(6.2f, 12.8f)
        }
    }

    val DotCircle = symbol("RunsDotCircle") {
        strokePath(it) {
            moveTo(12f, 4.4f)
            arcTo(7.6f, 7.6f, 0f, true, false, 12f, 19.6f)
            arcTo(7.6f, 7.6f, 0f, true, false, 12f, 4.4f)
            moveTo(8.8f, 12.2f); lineTo(11f, 14.4f); lineTo(15.6f, 9.6f)
        }
    }

    val OpenRing = symbol("RunsOpenRing", 1.6f) {
        strokePath(it) {
            moveTo(12f, 4.6f)
            arcTo(7.4f, 7.4f, 0f, true, false, 12f, 19.4f)
            arcTo(7.4f, 7.4f, 0f, true, false, 12f, 4.6f)
        }
    }

    // ---- Proteção ----
    val DnsNode = symbol("RunsDnsNode") {
        strokePath(it) {
            moveTo(12f, 4.2f)
            arcTo(7.8f, 7.8f, 0f, true, false, 12f, 19.8f)
            arcTo(7.8f, 7.8f, 0f, true, false, 12f, 4.2f)
            moveTo(4.6f, 12f); lineTo(19.4f, 12f)
            moveTo(12f, 4.2f)
            curveTo(15f, 7.2f, 15f, 16.8f, 12f, 19.8f)
            moveTo(12f, 4.2f)
            curveTo(9f, 7.2f, 9f, 16.8f, 12f, 19.8f)
        }
    }

    val InfoDot = symbol("RunsInfoDot") {
        strokePath(it) {
            moveTo(12f, 4.4f)
            arcTo(7.6f, 7.6f, 0f, true, false, 12f, 19.6f)
            arcTo(7.6f, 7.6f, 0f, true, false, 12f, 4.4f)
            moveTo(12f, 11.4f); lineTo(12f, 15.8f)
        }
        fillDot(12f, 8.2f, 1.0f)
    }

    val ReturnKey = symbol("RunsReturnKey") {
        strokePath(it) {
            moveTo(15.2f, 4.6f)
            arcTo(7.4f, 7.4f, 0f, true, true, 5.2f, 14.8f)
            moveTo(4.8f, 10.6f); lineTo(5.1f, 15f); lineTo(9.4f, 14.8f)
        }
        strokePath(it) {
            moveTo(12f, 9.2f)
            arcTo(2.4f, 2.4f, 0f, true, false, 12f, 14f)
            arcTo(2.4f, 2.4f, 0f, true, false, 12f, 9.2f)
        }
    }

    val GlobeLine = symbol("RunsGlobeLine") {
        strokePath(it) {
            moveTo(12f, 4.2f)
            arcTo(7.8f, 7.8f, 0f, true, false, 12f, 19.8f)
            arcTo(7.8f, 7.8f, 0f, true, false, 12f, 4.2f)
            moveTo(5.4f, 8.8f); lineTo(18.6f, 8.8f)
            moveTo(5.4f, 15.2f); lineTo(18.6f, 15.2f)
        }
    }

    val GlyphText = symbol("RunsGlyphText") {
        strokePath(it) {
            moveTo(5.4f, 6.2f); lineTo(18.6f, 6.2f)
            moveTo(12f, 6.2f); lineTo(12f, 18.8f)
            moveTo(8.8f, 18.8f); lineTo(15.2f, 18.8f)
        }
    }

    val AppGrid = symbol("RunsAppGrid") {
        strokePath(it) {
            moveTo(5.4f, 5.4f); lineTo(10.2f, 5.4f); lineTo(10.2f, 10.2f); lineTo(5.4f, 10.2f); close()
            moveTo(13.8f, 5.4f); lineTo(18.6f, 5.4f); lineTo(18.6f, 10.2f); lineTo(13.8f, 10.2f); close()
            moveTo(5.4f, 13.8f); lineTo(10.2f, 13.8f); lineTo(10.2f, 18.6f); lineTo(5.4f, 18.6f); close()
            moveTo(13.8f, 13.8f); lineTo(18.6f, 13.8f); lineTo(18.6f, 18.6f); lineTo(13.8f, 18.6f); close()
        }
    }

    val WindowClock = symbol("RunsWindowClock") {
        strokePath(it) {
            moveTo(6.2f, 6.2f); lineTo(17.8f, 6.2f)
            arcTo(1.8f, 1.8f, 0f, false, true, 19.6f, 8f)
            lineTo(19.6f, 17.6f)
            arcTo(1.8f, 1.8f, 0f, false, true, 17.8f, 19.4f)
            lineTo(6.2f, 19.4f)
            arcTo(1.8f, 1.8f, 0f, false, true, 4.4f, 17.6f)
            lineTo(4.4f, 8f)
            arcTo(1.8f, 1.8f, 0f, false, true, 6.2f, 6.2f)
            moveTo(8.4f, 4.2f); lineTo(8.4f, 7.2f)
            moveTo(15.6f, 4.2f); lineTo(15.6f, 7.2f)
            moveTo(12f, 10.6f); lineTo(12f, 13.4f); lineTo(14.2f, 14.8f)
        }
    }

    val AlarmPlus = symbol("RunsAlarmPlus") {
        strokePath(it) {
            moveTo(12f, 5.6f)
            arcTo(7f, 7f, 0f, true, false, 12f, 19.6f)
            arcTo(7f, 7f, 0f, true, false, 12f, 5.6f)
            moveTo(12f, 9.6f); lineTo(12f, 15.6f)
            moveTo(9f, 12.6f); lineTo(15f, 12.6f)
            moveTo(4.8f, 6.6f); lineTo(7.4f, 4.2f)
            moveTo(19.2f, 6.6f); lineTo(16.6f, 4.2f)
        }
    }

    val TrashThin = symbol("RunsTrashThin", 1.65f) {
        strokePath(it) {
            moveTo(4.8f, 7f); lineTo(19.2f, 7f)
            moveTo(9.2f, 7f); lineTo(9.2f, 4.8f); lineTo(14.8f, 4.8f); lineTo(14.8f, 7f)
            moveTo(6.8f, 7f); lineTo(7.6f, 18.8f)
            arcTo(1.5f, 1.5f, 0f, false, false, 9.1f, 20.2f)
            lineTo(14.9f, 20.2f)
            arcTo(1.5f, 1.5f, 0f, false, false, 16.4f, 18.8f)
            lineTo(17.2f, 7f)
        }
    }

    // ---- Hábitos ----
    val TargetDiamond = symbol("RunsTargetDiamond") {
        strokePath(it) {
            moveTo(12f, 3.8f); lineTo(20.2f, 12f); lineTo(12f, 20.2f); lineTo(3.8f, 12f); close()
            moveTo(12f, 9.2f); arcTo(2.8f, 2.8f, 0f, true, false, 12f, 14.8f)
            arcTo(2.8f, 2.8f, 0f, true, false, 12f, 9.2f)
        }
    }

    val DiamondCheck = symbol("RunsDiamondCheck") {
        strokePath(it) {
            moveTo(12f, 3.8f); lineTo(20.2f, 12f); lineTo(12f, 20.2f); lineTo(3.8f, 12f); close()
            moveTo(8.8f, 12.2f); lineTo(11f, 14.4f); lineTo(15.2f, 9.8f)
        }
    }

    val StreakSpark = symbol("RunsStreakSpark") {
        strokePath(it) {
            moveTo(12.6f, 4.2f)
            curveTo(14.6f, 7.6f, 18.4f, 9.4f, 18.4f, 14.2f)
            arcTo(6.4f, 6.4f, 0f, false, true, 5.6f, 14.2f)
            curveTo(5.6f, 11.4f, 7.2f, 9.6f, 8.6f, 8.2f)
            curveTo(8.8f, 10f, 10f, 10.6f, 10.8f, 10.6f)
            curveTo(11.4f, 8.2f, 11.6f, 6.2f, 12.6f, 4.2f)
        }
    }

    val TrendCheck = symbol("RunsTrendCheck") {
        strokePath(it) {
            moveTo(4.6f, 15.8f); lineTo(9.4f, 11f); lineTo(13f, 14.4f); lineTo(19.4f, 7.4f)
            moveTo(15.2f, 7.4f); lineTo(19.4f, 7.4f); lineTo(19.4f, 11.6f)
        }
    }

    // ---- Progresso ----
    val ArrowUpRight = symbol("RunsArrowUpRight", 1.85f) {
        strokePath(it) {
            moveTo(6.6f, 17.4f); lineTo(17.4f, 6.6f)
            moveTo(9.6f, 6.6f); lineTo(17.4f, 6.6f); lineTo(17.4f, 14.4f)
        }
    }

    val ArrowDownRight = symbol("RunsArrowDownRight", 1.85f) {
        strokePath(it) {
            moveTo(6.6f, 6.6f); lineTo(17.4f, 17.4f)
            moveTo(9.6f, 17.4f); lineTo(17.4f, 17.4f); lineTo(17.4f, 9.6f)
        }
    }

    val TrendFlat = symbol("RunsTrendFlat", 1.85f) {
        strokePath(it) {
            moveTo(5.6f, 12f); lineTo(18.4f, 12f)
            moveTo(14.4f, 8.2f); lineTo(18.4f, 12f); lineTo(14.4f, 15.8f)
        }
    }

    val ClockRing = symbol("RunsClockRing") {
        strokePath(it) {
            moveTo(12f, 4.4f)
            arcTo(7.6f, 7.6f, 0f, true, false, 12f, 19.6f)
            arcTo(7.6f, 7.6f, 0f, true, false, 12f, 4.4f)
            moveTo(12f, 8.2f); lineTo(12f, 12.2f); lineTo(15.2f, 14.2f)
        }
    }

    val CrownPeak = symbol("RunsCrownPeak") {
        strokePath(it) {
            moveTo(4.2f, 17.2f)
            lineTo(5.4f, 8.4f)
            lineTo(9.6f, 12f)
            lineTo(12f, 6.2f)
            lineTo(14.4f, 12f)
            lineTo(18.6f, 8.4f)
            lineTo(19.8f, 17.2f)
            close()
        }
    }

    val CalendarDot = symbol("RunsCalendarDot") {
        strokePath(it) {
            moveTo(6.2f, 6.2f); lineTo(17.8f, 6.2f)
            arcTo(1.8f, 1.8f, 0f, false, true, 19.6f, 8f)
            lineTo(19.6f, 17.8f)
            arcTo(1.8f, 1.8f, 0f, false, true, 17.8f, 19.6f)
            lineTo(6.2f, 19.6f)
            arcTo(1.8f, 1.8f, 0f, false, true, 4.4f, 17.8f)
            lineTo(4.4f, 8f)
            arcTo(1.8f, 1.8f, 0f, false, true, 6.2f, 6.2f)
            moveTo(4.4f, 10.6f); lineTo(19.6f, 10.6f)
            moveTo(8.6f, 4.2f); lineTo(8.6f, 7.2f)
            moveTo(15.4f, 4.2f); lineTo(15.4f, 7.2f)
        }
        fillDot(12f, 15.2f, 1.5f)
    }

    val CompareBars = symbol("RunsCompareBars") {
        strokePath(it) {
            moveTo(7.4f, 19.2f); lineTo(7.4f, 10.8f)
            moveTo(12f, 19.2f); lineTo(12f, 6.4f)
            moveTo(16.6f, 19.2f); lineTo(16.6f, 13.4f)
            moveTo(4.6f, 19.2f); lineTo(19.4f, 19.2f)
        }
    }

    val DeviceOutline = symbol("RunsDeviceOutline") {
        strokePath(it) {
            moveTo(8.2f, 3.6f); lineTo(15.8f, 3.6f)
            arcTo(1.8f, 1.8f, 0f, false, true, 17.6f, 5.4f)
            lineTo(17.6f, 18.6f)
            arcTo(1.8f, 1.8f, 0f, false, true, 15.8f, 20.4f)
            lineTo(8.2f, 20.4f)
            arcTo(1.8f, 1.8f, 0f, false, true, 6.4f, 18.6f)
            lineTo(6.4f, 5.4f)
            arcTo(1.8f, 1.8f, 0f, false, true, 8.2f, 3.6f)
            moveTo(10.6f, 17.2f); lineTo(13.4f, 17.2f)
        }
    }

    val MedalHex = symbol("RunsMedalHex") {
        strokePath(it) {
            moveTo(12f, 4.2f)
            lineTo(18f, 7.6f)
            lineTo(18f, 14.4f)
            lineTo(12f, 17.8f)
            lineTo(6f, 14.4f)
            lineTo(6f, 7.6f)
            close()
            moveTo(9.4f, 16.4f); lineTo(8.2f, 20.8f); lineTo(12f, 18.8f); lineTo(15.8f, 20.8f); lineTo(14.6f, 16.4f)
        }
    }

    val HubNodes = symbol("RunsHubNodes") {
        strokePath(it) {
            moveTo(12f, 9.6f); arcTo(2.4f, 2.4f, 0f, true, false, 12f, 14.4f)
            arcTo(2.4f, 2.4f, 0f, true, false, 12f, 9.6f)
            moveTo(12f, 5.8f); lineTo(12f, 9.6f)
            moveTo(7.4f, 16.6f); lineTo(10f, 13.8f)
            moveTo(16.6f, 16.6f); lineTo(14f, 13.8f)
        }
        fillDot(12f, 4.6f, 1.3f)
        fillDot(6.2f, 17.8f, 1.3f)
        fillDot(17.8f, 17.8f, 1.3f)
    }

    // ---- Ajustes (cada linha com símbolo próprio; ZERO duplicatas e ZERO substituição por CheckCircle) ----
    val ThemeArc = symbol("RunsThemeArc") {
        strokePath(it) {
            moveTo(12f, 4.4f)
            arcTo(7.6f, 7.6f, 0f, true, false, 12f, 19.6f)
            arcTo(7.6f, 7.6f, 0f, true, false, 12f, 4.4f)
            moveTo(12f, 4.4f); lineTo(12f, 19.6f)
            moveTo(12f, 8.6f); lineTo(16.8f, 8.6f)
            moveTo(12f, 12f); lineTo(19f, 12f)
            moveTo(12f, 15.4f); lineTo(16.8f, 15.4f)
        }
    }

    val SmileArc = symbol("RunsSmileArc") {
        strokePath(it) {
            moveTo(12f, 4.4f)
            arcTo(7.6f, 7.6f, 0f, true, false, 12f, 19.6f)
            arcTo(7.6f, 7.6f, 0f, true, false, 12f, 4.4f)
            moveTo(8.8f, 13.8f)
            curveTo(9.8f, 15.8f, 14.2f, 15.8f, 15.2f, 13.8f)
        }
        fillDot(9.4f, 10f, 1.1f)
        fillDot(14.6f, 10f, 1.1f)
    }

    val FigureJoint = symbol("RunsFigureJoint") {
        strokePath(it) {
            moveTo(12f, 4.6f); arcTo(1.8f, 1.8f, 0f, true, false, 12f, 8.2f)
            arcTo(1.8f, 1.8f, 0f, true, false, 12f, 4.6f)
            moveTo(5.8f, 10.6f); lineTo(18.2f, 10.6f)
            moveTo(12f, 10.6f); lineTo(12f, 14.8f)
            moveTo(12f, 14.8f); lineTo(8.4f, 19.8f)
            moveTo(12f, 14.8f); lineTo(15.6f, 19.8f)
        }
    }

    val FloatingWindow = symbol("RunsFloatingWindow") {
        strokePath(it) {
            moveTo(4.4f, 6.2f); lineTo(17.8f, 6.2f)
            arcTo(1.6f, 1.6f, 0f, false, true, 19.4f, 7.8f)
            lineTo(19.4f, 16.2f)
            arcTo(1.6f, 1.6f, 0f, false, true, 17.8f, 17.8f)
            lineTo(4.4f, 17.8f)
            close()
            moveTo(11.6f, 11.4f); lineTo(16.6f, 11.4f); lineTo(16.6f, 15.2f); lineTo(11.6f, 15.2f); close()
        }
    }

    val WindowRestore = symbol("RunsWindowRestore") {
        strokePath(it) {
            moveTo(12f, 4.6f); arcTo(7.4f, 7.4f, 0f, true, true, 5f, 14.4f)
            moveTo(4.6f, 10.4f); lineTo(4.8f, 14.6f); lineTo(8.8f, 14.2f)
            moveTo(9.8f, 10.2f); lineTo(15.2f, 10.2f); lineTo(15.2f, 14.4f); lineTo(9.8f, 14.4f); close()
        }
    }

    val LinkRings = symbol("RunsLinkRings") {
        strokePath(it) {
            moveTo(10.6f, 13.4f)
            lineTo(8.6f, 15.4f)
            arcTo(3.2f, 3.2f, 0f, false, true, 4.2f, 10.8f)
            lineTo(7.4f, 7.6f)
            arcTo(3.2f, 3.2f, 0f, false, true, 11.9f, 7.6f)
            moveTo(13.4f, 10.6f)
            lineTo(15.4f, 8.6f)
            arcTo(3.2f, 3.2f, 0f, false, true, 19.8f, 13.2f)
            lineTo(16.6f, 16.4f)
            arcTo(3.2f, 3.2f, 0f, false, true, 12.1f, 16.4f)
        }
    }

    val UnlinkRings = symbol("RunsUnlinkRings") {
        strokePath(it) {
            moveTo(4.8f, 4.8f); lineTo(19.2f, 19.2f)
            moveTo(9.6f, 14.4f); lineTo(7.8f, 16.2f)
            arcTo(3f, 3f, 0f, false, true, 3.8f, 12f)
            lineTo(6.2f, 9.6f)
            moveTo(14.4f, 9.6f); lineTo(16.2f, 7.8f)
            arcTo(3f, 3f, 0f, false, true, 20.2f, 12f)
            lineTo(17.8f, 14.4f)
        }
    }

    val MixerLines = symbol("RunsMixerLines") {
        strokePath(it) {
            moveTo(7f, 4.8f); lineTo(7f, 19.2f)
            moveTo(12f, 4.8f); lineTo(12f, 19.2f)
            moveTo(17f, 4.8f); lineTo(17f, 19.2f)
            moveTo(5f, 9f); lineTo(9f, 9f)
            moveTo(10f, 14.8f); lineTo(14f, 14.8f)
            moveTo(15f, 7.8f); lineTo(19f, 7.8f)
        }
    }

    val ClockLog = symbol("RunsClockLog") {
        strokePath(it) {
            moveTo(4.8f, 12f)
            arcTo(7.2f, 7.2f, 0f, true, true, 12f, 19.2f)
            moveTo(4.4f, 8.2f); lineTo(4.8f, 12.2f); lineTo(8.8f, 11.6f)
            moveTo(12f, 8.4f); lineTo(12f, 12.2f); lineTo(14.8f, 13.8f)
        }
    }

    val BootArc = symbol("RunsBootArc") {
        strokePath(it) {
            moveTo(12f, 4.4f); lineTo(12f, 11.2f)
            moveTo(7.4f, 6.8f)
            arcTo(7.4f, 7.4f, 0f, true, false, 16.6f, 6.8f)
        }
    }

    val BellWave = symbol("RunsBellWave") {
        strokePath(it) {
            moveTo(6.6f, 16.8f)
            lineTo(17.4f, 16.8f)
            moveTo(8f, 16.8f)
            lineTo(8f, 11.4f)
            arcTo(4f, 4f, 0f, false, true, 16f, 11.4f)
            lineTo(16f, 16.8f)
            moveTo(10.4f, 19.4f); arcTo(1.8f, 1.8f, 0f, false, false, 13.6f, 19.4f)
            moveTo(4.2f, 8.6f); arcTo(6f, 6f, 0f, false, true, 6.2f, 5.4f)
            moveTo(19.8f, 8.6f); arcTo(6f, 6f, 0f, false, false, 17.8f, 5.4f)
        }
    }

    val KeyTunnel = symbol("RunsKeyTunnel") {
        strokePath(it) {
            moveTo(8.6f, 15.8f)
            arcTo(3.6f, 3.6f, 0f, true, false, 8.6f, 8.6f)
            arcTo(3.6f, 3.6f, 0f, true, false, 8.6f, 15.8f)
            moveTo(12.2f, 12.2f); lineTo(19.8f, 12.2f)
            moveTo(17f, 12.2f); lineTo(17f, 15.4f)
            moveTo(19.4f, 12.2f); lineTo(19.4f, 14.6f)
        }
    }

    val BatteryCell = symbol("RunsBatteryCell") {
        strokePath(it) {
            moveTo(4.4f, 8.2f); lineTo(17.4f, 8.2f)
            arcTo(1.6f, 1.6f, 0f, false, true, 19f, 9.8f)
            lineTo(19f, 14.2f)
            arcTo(1.6f, 1.6f, 0f, false, true, 17.4f, 15.8f)
            lineTo(4.4f, 15.8f)
            arcTo(1.6f, 1.6f, 0f, false, true, 2.8f, 14.2f)
            lineTo(2.8f, 9.8f)
            arcTo(1.6f, 1.6f, 0f, false, true, 4.4f, 8.2f)
            moveTo(21.2f, 10.6f); lineTo(21.2f, 13.4f)
            moveTo(11.6f, 9.8f); lineTo(9.8f, 12.2f); lineTo(12.4f, 12.2f); lineTo(10.6f, 14.4f)
        }
    }

    val GuardHex = symbol("RunsGuardHex") {
        strokePath(it) {
            moveTo(12f, 3.6f)
            lineTo(19f, 7.2f)
            lineTo(19f, 15.2f)
            lineTo(12f, 20.4f)
            lineTo(5f, 15.2f)
            lineTo(5f, 7.2f)
            close()
            moveTo(9.4f, 12.2f); lineTo(11.2f, 14f); lineTo(14.8f, 10f)
        }
    }

    val BellRing = symbol("RunsBellRing") {
        strokePath(it) {
            moveTo(6.2f, 17f); lineTo(17.8f, 17f)
            moveTo(7.6f, 17f); lineTo(7.6f, 11.2f)
            arcTo(4.4f, 4.4f, 0f, false, true, 16.4f, 11.2f)
            lineTo(16.4f, 17f)
            moveTo(10.2f, 19.6f); arcTo(2f, 2f, 0f, false, false, 13.8f, 19.6f)
        }
    }

    val PadlockPin = symbol("RunsPadlockPin") {
        strokePath(it) {
            moveTo(8.4f, 10.8f); lineTo(8.4f, 8f)
            arcTo(3.6f, 3.6f, 0f, false, true, 15.6f, 8f)
            lineTo(15.6f, 10.8f)
            moveTo(6.4f, 10.8f); lineTo(17.6f, 10.8f)
            arcTo(1.8f, 1.8f, 0f, false, true, 19.4f, 12.6f)
            lineTo(19.4f, 18.6f)
            arcTo(1.8f, 1.8f, 0f, false, true, 17.6f, 20.4f)
            lineTo(6.4f, 20.4f)
            arcTo(1.8f, 1.8f, 0f, false, true, 4.6f, 18.6f)
            lineTo(4.6f, 12.6f)
            arcTo(1.8f, 1.8f, 0f, false, true, 6.4f, 10.8f)
        }
        fillDot(10f, 15.6f, 1.0f)
        fillDot(14f, 15.6f, 1.0f)
    }

    val UpdateCircle = symbol("RunsUpdateCircle") {
        strokePath(it) {
            moveTo(12f, 4.4f)
            arcTo(7.6f, 7.6f, 0f, true, false, 12f, 19.6f)
            arcTo(7.6f, 7.6f, 0f, true, false, 12f, 4.4f)
            moveTo(12f, 15.6f); lineTo(12f, 8.8f)
            moveTo(8.8f, 12f); lineTo(12f, 8.8f); lineTo(15.2f, 12f)
        }
    }

    val CloudArrowDown = symbol("RunsCloudArrowDown") {
        strokePath(it) {
            moveTo(7.4f, 15.8f)
            arcTo(4f, 4f, 0f, false, true, 7.6f, 7.8f)
            arcTo(5.2f, 5.2f, 0f, false, true, 17.4f, 9.2f)
            arcTo(3.4f, 3.4f, 0f, false, true, 17.2f, 15.8f)
            moveTo(12f, 11.4f); lineTo(12f, 19.2f)
            moveTo(9.2f, 16.4f); lineTo(12f, 19.2f); lineTo(14.8f, 16.4f)
        }
    }

    val UsageBars = symbol("RunsUsageBars") {
        strokePath(it) {
            moveTo(5.4f, 19f); lineTo(5.4f, 14f)
            moveTo(10f, 19f); lineTo(10f, 8f)
            moveTo(14.6f, 19f); lineTo(14.6f, 11.2f)
            moveTo(19.2f, 19f); lineTo(19.2f, 5.6f)
        }
    }

    val LayersStack = symbol("RunsLayersStack") {
        strokePath(it) {
            moveTo(12f, 4.6f); lineTo(20f, 9f); lineTo(12f, 13.4f); lineTo(4f, 9f); close()
            moveTo(4f, 13f); lineTo(12f, 17.4f); lineTo(20f, 13f)
            moveTo(4f, 16.8f); lineTo(12f, 20.6f); lineTo(20f, 16.8f)
        }
    }

    val EyeOffLine = symbol("RunsEyeOffLine") {
        strokePath(it) {
            moveTo(4.6f, 4.6f); lineTo(19.4f, 19.4f)
            moveTo(4.2f, 12f)
            curveTo(6.4f, 8.2f, 9.2f, 6.8f, 12f, 6.8f)
            curveTo(14.8f, 6.8f, 17.6f, 8.2f, 19.8f, 12f)
            moveTo(6.8f, 14.8f)
            curveTo(8.4f, 16.4f, 10.2f, 17.2f, 12f, 17.2f)
            curveTo(13.8f, 17.2f, 15.6f, 16.4f, 17.2f, 14.8f)
        }
    }

    val ReplayArc = symbol("RunsReplayArc") {
        strokePath(it) {
            moveTo(12f, 4.8f)
            arcTo(7.2f, 7.2f, 0f, true, true, 5.2f, 9.6f)
            moveTo(4.8f, 5.2f); lineTo(5f, 9.8f); lineTo(9.4f, 9.4f)
        }
    }

    val ChevronRight = symbol("RunsChevronRight", 1.75f) {
        strokePath(it) {
            moveTo(9.4f, 6.6f); lineTo(14.8f, 12f); lineTo(9.4f, 17.4f)
        }
    }

    val ChevronDown = symbol("RunsChevronDown", 1.75f) {
        strokePath(it) {
            moveTo(6.6f, 9.4f); lineTo(12f, 14.8f); lineTo(17.4f, 9.4f)
        }
    }

    val ChevronUp = symbol("RunsChevronUp", 1.75f) {
        strokePath(it) {
            moveTo(6.6f, 14.6f); lineTo(12f, 9.2f); lineTo(17.4f, 14.6f)
        }
    }

    val MinusRing = symbol("RunsMinusRing", 1.7f) {
        strokePath(it) {
            moveTo(12f, 4.6f)
            arcTo(7.4f, 7.4f, 0f, true, false, 12f, 19.4f)
            arcTo(7.4f, 7.4f, 0f, true, false, 12f, 4.6f)
            moveTo(8.6f, 12f); lineTo(15.4f, 12f)
        }
    }

    val PlusRing = symbol("RunsPlusRing", 1.7f) {
        strokePath(it) {
            moveTo(12f, 4.6f)
            arcTo(7.4f, 7.4f, 0f, true, false, 12f, 19.4f)
            arcTo(7.4f, 7.4f, 0f, true, false, 12f, 4.6f)
            moveTo(8.6f, 12f); lineTo(15.4f, 12f)
            moveTo(12f, 8.6f); lineTo(12f, 15.4f)
        }
    }

    val InstallPackage = symbol("RunsInstallPackage") {
        strokePath(it) {
            moveTo(12f, 4.4f); lineTo(12f, 13.4f)
            moveTo(9.1f, 10.6f); lineTo(12f, 13.6f); lineTo(14.9f, 10.6f)
            moveTo(5.6f, 13.2f)
            lineTo(5.6f, 17.2f)
            arcTo(2.2f, 2.2f, 0f, false, false, 7.8f, 19.4f)
            lineTo(16.2f, 19.4f)
            arcTo(2.2f, 2.2f, 0f, false, false, 18.4f, 17.2f)
            lineTo(18.4f, 13.2f)
        }
    }

    val MoonSleep = symbol("RunsMoonSleep") {
        strokePath(it) {
            moveTo(18.6f, 14.4f)
            arcTo(7.4f, 7.4f, 0f, true, true, 9.6f, 5.4f)
            arcTo(5.8f, 5.8f, 0f, false, false, 18.6f, 14.4f)
        }
    }

    val CopyClipboard = symbol("RunsCopyClipboard") {
        strokePath(it) {
            moveTo(9f, 8.2f); lineTo(18.2f, 8.2f)
            arcTo(1.6f, 1.6f, 0f, false, true, 19.8f, 9.8f)
            lineTo(19.8f, 19f)
            arcTo(1.6f, 1.6f, 0f, false, true, 18.2f, 20.6f)
            lineTo(9f, 20.6f)
            arcTo(1.6f, 1.6f, 0f, false, true, 7.4f, 19f)
            lineTo(7.4f, 9.8f)
            arcTo(1.6f, 1.6f, 0f, false, true, 9f, 8.2f)
            moveTo(15.2f, 5.4f); lineTo(6.2f, 5.4f)
            arcTo(1.6f, 1.6f, 0f, false, false, 4.6f, 7f)
            lineTo(4.6f, 15.8f)
        }
    }

    val SignOutExit = symbol("RunsSignOutExit") {
        strokePath(it) {
            moveTo(10.6f, 4.6f); lineTo(6.6f, 4.6f)
            arcTo(1.8f, 1.8f, 0f, false, false, 4.8f, 6.4f)
            lineTo(4.8f, 17.6f)
            arcTo(1.8f, 1.8f, 0f, false, false, 6.6f, 19.4f)
            lineTo(10.6f, 19.4f)
            moveTo(15.4f, 8.4f); lineTo(19.2f, 12f); lineTo(15.4f, 15.6f)
            moveTo(9.4f, 12f); lineTo(19f, 12f)
        }
    }
}
