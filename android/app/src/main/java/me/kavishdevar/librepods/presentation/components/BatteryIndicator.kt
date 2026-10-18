/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package me.kavishdevar.librepods.presentation.components


import me.kavishdevar.librepods.presentation.theme.LocalDesignSystem
import me.kavishdevar.librepods.presentation.theme.DesignSystem
import me.kavishdevar.librepods.presentation.theme.AppleColors
import me.kavishdevar.librepods.presentation.theme.AppleShape
import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.data.BatteryStatus
import me.kavishdevar.librepods.presentation.components.BatteryRingGeometry.LIMIT_MARK_DEG
import me.kavishdevar.librepods.presentation.components.BatteryRingGeometry.TICK_INNER_RADIUS
import me.kavishdevar.librepods.presentation.theme.LibrePodsTheme
import me.kavishdevar.librepods.presentation.theme.sfProFamily
import kotlin.math.cos
import kotlin.math.sin

/**
 * A battery ring with its percentage underneath, as in the iOS 27 AirPods page's header: a 35 pt
 * ring with a 3 pt stroke and a 17 pt grey percentage, a bolt inside while charging. With [limit]
 * (the buds held at the Optimized Charge Limit) it draws iOS's limit ring, see
 * [BatteryRingGeometry]. [caseBadge] puts iOS's case badge before the percentage, as with the buds
 * apart; [prefix] is any other symbol before it.
 */
@Composable
fun BatteryIndicator(
    batteryPercentage: Int,
    status: Int,
    prefix: String = "",
    previousCharging: Boolean = false,
    limit: Int? = null,
    caseBadge: Boolean = false,
) {
    val isDarkTheme = isSystemInDarkTheme()
    val apple = LocalDesignSystem.current == DesignSystem.Apple
    val batteryTextColor = if (apple) AppleColors.secondaryLabel() else MaterialTheme.colorScheme.onSurface
    val batteryFillColor = colorResource(R.color.battery_level)

    val initialScale = if (previousCharging) 1f else 0f
    val scaleAnim = remember { Animatable(initialScale) }
    val charging = status == BatteryStatus.CHARGING || status == BatteryStatus.OPTIMIZED_CHARGING
    val targetScale = if (charging) 1f else 0f

    LaunchedEffect(previousCharging, charging) {
        scaleAnim.animateTo(targetScale, animationSpec = tween(durationMillis = 250))
    }

    Column(
        modifier = Modifier.padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // iOS 27 sets the digits' tops 10 pt under the ring (measured from iPadOS 27).
        Box(
            modifier = Modifier.padding(bottom = if (apple) 2.dp else 4.dp), contentAlignment = Alignment.Center
        ) {
            val strokeWidthPx = with(LocalDensity.current) { (if (apple) 3.dp else 4.dp).toPx() }
            val trackColor = if (apple) Color(BatteryRingGeometry.TRACK_ARGB)
                else if (isDarkTheme) Color(0xFF272728) else Color(0xFFE3E3E8)
            val limitColor = Color(BatteryRingGeometry.LIMIT_ARGB)

            Canvas(modifier = Modifier.size(if (apple) 35.dp else 34.dp)) {
                val inset = strokeWidthPx / 2
                val arcTopLeft = Offset(inset, inset)
                val arcSize = Size(size.width - strokeWidthPx, size.height - strokeWidthPx)
                val round = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val sweep = BatteryRingGeometry.fillSweep(batteryPercentage, limit)
                val radius = arcSize.width / 2
                fun pointAt(angle: Float, fraction: Float): Offset {
                    val radians = Math.toRadians(angle.toDouble())
                    return Offset(center.x + radius * fraction * sin(radians).toFloat(),
                        center.y - radius * fraction * cos(radians).toFloat())
                }

                if (limit == null) {
                    drawArc(trackColor, 0f, 360f, false, arcTopLeft, arcSize, style = Stroke(width = strokeWidthPx))
                    if (sweep > 0f) drawArc(batteryFillColor, -90f, sweep, false, arcTopLeft, arcSize, style = round)
                } else if (BatteryRingGeometry.reached(batteryPercentage, limit)) {
                    // Up to the mark and down the tick in one stroke, so the corner is rounded.
                    val inner = pointAt(LIMIT_MARK_DEG, TICK_INNER_RADIUS)
                    val path = Path().apply {
                        arcTo(Rect(arcTopLeft, arcSize), -90f, sweep, forceMoveTo = true)
                        lineTo(inner.x, inner.y)
                    }
                    drawPath(path, batteryFillColor, style = round)
                } else {
                    // Grey from the level to the mark and down the tick, the fill over it.
                    val path = Path().apply {
                        arcTo(Rect(arcTopLeft, arcSize), -90f + sweep, LIMIT_MARK_DEG - sweep, forceMoveTo = true)
                        val inner = pointAt(LIMIT_MARK_DEG, TICK_INNER_RADIUS)
                        lineTo(inner.x, inner.y)
                    }
                    drawPath(path, limitColor, style = round)
                    if (sweep > 0f) drawArc(batteryFillColor, -90f, sweep, false, arcTopLeft, arcSize, style = round)
                }
            }

            Text(
                text = "􀋦", style = TextStyle(
                    fontSize = 14.sp,
                    fontFamily = sfProFamily,
                    color = batteryFillColor,
                    textAlign = TextAlign.Center
                ), modifier = Modifier.scale(scaleAnim.value)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (caseBadge) {
                CaseBadge()
                Spacer(Modifier.width(5.5.dp))
            }
            val fontSize = if (apple) 17.sp else 14.sp
            Text(
                // As on iOS, a symbol before the percentage (L, R) is smaller and centered on the digits.
                text = buildAnnotatedString {
                    if (prefix.isNotEmpty()) {
                        withStyle(SpanStyle(fontSize = fontSize * SYMBOL_SCALE, baselineShift = BaselineShift(SYMBOL_RAISE))) {
                            append(prefix)
                        }
                        // A space a little narrower than SF Pro's, for iOS's 6.5 pt gap.
                        withStyle(SpanStyle(letterSpacing = (-0.9).sp)) { append(" ") }
                    }
                    append("$batteryPercentage%")
                },
                color = batteryTextColor,
                style = TextStyle(
                    fontSize = fontSize,
                    fontFamily = sfProFamily,
                    textAlign = TextAlign.Center
                ),
            )
        }
    }
}

/** iOS 27 sets L and R at 13 pt beside the 17 pt percentage, centered on its cap height. */
private const val SYMBOL_SCALE = 13f / 17f
/** Raises the smaller symbol by the difference in half cap heights, as a fraction of its size. */
private const val SYMBOL_RAISE = (1f - SYMBOL_SCALE) * 0.352f / SYMBOL_SCALE

/**
 * The case's badge before its percentage in the iOS 27 header with the buds apart: the case with
 * sound waves (SF Symbol U+101503, 17 × 7 pt) on a small tile, light with a black glyph or near
 * black with a faint rim and a white glyph (measured from iPadOS 27).
 */
@Composable
private fun CaseBadge() {
    val dark = isSystemInDarkTheme()
    val shape = AppleShape(5.dp)
    val fill = if (dark) listOf(Color(0xFF0B0B0B), Color(0xFF020202)) else listOf(Color(0xFFEEEEEE), Color(0xFFE4E4E4))
    Box(
        modifier = Modifier
            .size(width = 20.dp, height = 19.dp)
            .clip(shape)
            .background(Brush.verticalGradient(fill))
            .then(if (dark) Modifier.border(0.5.dp, Color(0xFF242424), shape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "􁔃",
            style = TextStyle(fontSize = 8.5.sp, fontFamily = sfProFamily,
                color = if (dark) Color.White else Color.Black)
        )
    }
}

@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun BatteryIndicatorPreview() {
    LibrePodsTheme(m3eEnabled = false) {
        BatteryIndicator(
            batteryPercentage = 79,
            status = BatteryStatus.OPTIMIZED_CHARGING,
            prefix = "􁣥",
            previousCharging = false,
            limit = 80
        )
    }
}
