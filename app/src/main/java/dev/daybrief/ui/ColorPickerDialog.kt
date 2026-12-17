package dev.daybrief.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import dev.daybrief.R
import dev.daybrief.data.Background
import dev.daybrief.data.BirthdayStyle
import dev.daybrief.data.FlightMarkerStyle
import dev.daybrief.data.GlassStyle
import dev.daybrief.data.Settings
import dev.daybrief.data.SummaryLength
import dev.daybrief.data.TempUnit
import dev.daybrief.data.ThemeTone
import dev.daybrief.widget.GlassBackdrop
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import android.graphics.Color as AColor
import androidx.compose.ui.res.stringResource

data class ColorPreset(@androidx.annotation.StringRes val name: Int, val argb: Int)

val SOLID_COLOR_PRESETS = listOf(
    ColorPreset(R.string.color_pure_black, 0xFF000000.toInt()),
    ColorPreset(R.string.color_obsidian, 0xFF101418.toInt()),
    ColorPreset(R.string.color_charcoal, 0xFF1E2229.toInt()),
    ColorPreset(R.string.color_midnight, 0xFF0F1B33.toInt()),
    ColorPreset(R.string.color_deep_forest, 0xFF0D241C.toInt()),
    ColorPreset(R.string.color_deep_teal, 0xFF0E2429.toInt()),
    ColorPreset(R.string.color_deep_plum, 0xFF22152E.toInt()),
    ColorPreset(R.string.color_burgundy, 0xFF2B1219.toInt()),
    ColorPreset(R.string.color_espresso, 0xFF241A14.toInt()),
    ColorPreset(R.string.color_slate, 0xFF2D333B.toInt()),
    ColorPreset(R.string.color_soft_mist, 0xFFE8EDF2.toInt()),
    ColorPreset(R.string.color_warm_paper, 0xFFF3EFE6.toInt()),
)

val GLASS_COLOR_PRESETS = listOf(
    ColorPreset(R.string.color_dark_slate, 0xFF101418.toInt()),
    ColorPreset(R.string.color_pure_black, 0xFF000000.toInt()),
    ColorPreset(R.string.color_frosted_white, 0xFFFFFFFF.toInt()),
    ColorPreset(R.string.color_ice_blue, 0xFF7EB8F0.toInt()),
    ColorPreset(R.string.color_mint_glass, 0xFFA9F0D0.toInt()),
    ColorPreset(R.string.color_deep_ocean, 0xFF0F2942.toInt()),
    ColorPreset(R.string.color_emerald, 0xFF0B3B2D.toInt()),
    ColorPreset(R.string.color_indigo, 0xFF1E1B4B.toInt()),
    ColorPreset(R.string.color_amethyst, 0xFF3B1D5E.toInt()),
    ColorPreset(R.string.color_rose_tint, 0xFF4A1D35.toInt()),
    ColorPreset(R.string.color_amber_smoke, 0xFF3D2612.toInt()),
    ColorPreset(R.string.color_graphite, 0xFF2B303A.toInt()),
)

val ACCENT_COLOR_PRESETS = listOf(
    ColorPreset(R.string.color_mint, 0xFFA9F0D0.toInt()),
    ColorPreset(R.string.color_rose, 0xFFFFB4C8.toInt()),
    ColorPreset(R.string.color_coral, 0xFFFFB4A2.toInt()),
    ColorPreset(R.string.color_gold, 0xFFFFD166.toInt()),
    ColorPreset(R.string.color_sky, 0xFF8EC5FC.toInt()),
    ColorPreset(R.string.color_lavender, 0xFFD0BCFF.toInt()),
    ColorPreset(R.string.color_aqua, 0xFF7CE8E1.toInt()),
    ColorPreset(R.string.color_lime, 0xFFC5E86C.toInt()),
    ColorPreset(R.string.color_tangerine, 0xFFFFAB76.toInt()),
    ColorPreset(R.string.color_periwinkle, 0xFFA5B4FC.toInt()),
    ColorPreset(R.string.color_ruby, 0xFFF28B82.toInt()),
    ColorPreset(R.string.color_white, 0xFFFFFFFF.toInt()),
)

fun presetNameOrHex(context: android.content.Context, argb: Int, presets: List<ColorPreset>): String {
    val opaque = argb or 0xFF000000.toInt()
    val match = presets.firstOrNull { (it.argb or 0xFF000000.toInt()) == opaque }
    return if (match != null) "${context.getString(match.name)} · ${GlassBackdrop.formatHex(opaque)}" else GlassBackdrop.formatHex(opaque)
}

@Composable
fun ColorSwatchCircle(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
    )
}

/**
 * Live preview matching the main Wide Thin (4x1) widget layout over a vibrant wallpaper gradient,
 * so background style, glass amount, dots, markers, AQI/wind, and flight card updates are visible in place.
 */
@Composable
fun BackgroundPreviewCard(
    settings: Settings,
    liveGlassAmount: Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val previewSettings = settings.copy(glassAmount = liveGlassAmount)
    val palette = GlassBackdrop.paletteFor(context, previewSettings)
    val lightSurface = palette.ink.luminance() < 0.5f
    val projected = palette.projectedGlass
    val today = remember { LocalDate.now() }
    val l = remember(context) { dev.daybrief.data.L10n(context.resources, context.resources.configuration.locales[0]) }
    val locale = l.locale
    val monthText = remember(today) { DateTimeFormatter.ofPattern("LLL", locale).format(today) }
    val shortDay = remember(today) { DateTimeFormatter.ofPattern("EEE", locale).format(today) }
    val fullDay = remember(today) { DateTimeFormatter.ofPattern("EEEE", locale).format(today) }

    val glossyBitmap = if ((previewSettings.background == Background.GLASS) && (previewSettings.glassStyle == GlassStyle.LIQUID)) {
        remember(previewSettings.glassColor, previewSettings.glassAmount) {
            GlassBackdrop.renderGlossyGlass(
                widthDp = 340f,
                heightDp = 104f,
                tintArgb = previewSettings.glassColor,
                amount = previewSettings.glassAmount,
                cornerRadiusDp = 22f,
            ).asImageBitmap()
        }
    } else {
        null
    }

    val busyDotBmp = if (projected) remember(palette.busyDot) { GlassBackdrop.renderProjectedDot(palette.busyDot.toArgb(), isQuiet = false).asImageBitmap() } else null
    val quietDotBmp = if (projected) remember(palette.dim) { GlassBackdrop.renderProjectedDot(palette.dim.toArgb(), isQuiet = true).asImageBitmap() } else null
    val bdayDotBmp = if (projected) remember(palette.birthday) { GlassBackdrop.renderProjectedDot(palette.birthday.toArgb(), isQuiet = false).asImageBitmap() } else null
    val flightDotBmp = if (projected) remember(palette.flight) { GlassBackdrop.renderProjectedDot(palette.flight.toArgb(), isQuiet = false).asImageBitmap() } else null
    val todayBmp = if (projected) remember(palette.ink) { GlassBackdrop.renderProjectedIcon(context, R.drawable.ic_dot_today, palette.ink.toArgb(), 40).asImageBitmap() } else null
    val cakeBmp = if (projected && previewSettings.birthdayStyle == BirthdayStyle.CAKE) {
        remember(palette.birthday) { GlassBackdrop.renderProjectedIcon(context, R.drawable.ic_dot_cake, palette.birthday.toArgb(), 40).asImageBitmap() }
    } else null
    val planeBmp = if (projected && previewSettings.flightMarkerStyle == FlightMarkerStyle.PLANE) {
        remember(palette.flight) { GlassBackdrop.renderProjectedIcon(context, R.drawable.ic_dot_plane, palette.flight.toArgb(), 40).asImageBitmap() }
    } else null
    val calIconBmp = if (projected) {
        remember(palette.soft) { GlassBackdrop.renderProjectedIcon(context, R.drawable.ic_event, palette.soft.toArgb(), 36).asImageBitmap() }
    } else null

    val flightAccent = if (lightSurface) Color(0xFF8A5A00) else Color(0xFFFFD66B)
    val cardBmp = if (projected) {
        remember(flightAccent, lightSurface) {
            GlassBackdrop.renderProjectedCard(
                widthDp = 176f,
                heightDp = 76f,
                accentArgb = flightAccent.toArgb(),
                lightSurface = lightSurface,
                cornerRadiusDp = 13f,
            ).asImageBitmap()
        }
    } else null
    val pillBmp = if (projected) {
        remember(flightAccent, lightSurface) {
            GlassBackdrop.renderProjectedPill(flightAccent.toArgb(), lightSurface).asImageBitmap()
        }
    } else null

    val wallpaperBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF1D3557),
            Color(0xFF457B9D),
            Color(0xFF6D3B6E),
            Color(0xFFE07A5F),
        ),
    )

    val noPad = remember { PlatformTextStyle(includeFontPadding = false) }
    val sampleTemp = when (previewSettings.tempUnit) {
        TempUnit.CELSIUS -> "10°C"
        TempUnit.FAHRENHEIT -> "50°F"
        TempUnit.KELVIN -> "283 K"
    }
    val sampleRange = when (previewSettings.tempUnit) {
        TempUnit.CELSIUS -> l.s(R.string.sky_clear) + " · 20° / 9°"
        TempUnit.FAHRENHEIT -> l.s(R.string.sky_clear) + " · 68° / 48°"
        TempUnit.KELVIN -> l.s(R.string.sky_clear) + " · 293 / 282 K"
    }

    // Representative 30-day sample (2x15 grid matching WideThinLayout).
    val sampleBusy = remember { setOf(1, 3, 4, 6, 7, 17, 19) }
    val sampleBirthdays = remember { setOf(9) }
    val sampleFlights = remember { setOf(2, 18) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(126.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(wallpaperBrush)
            .padding(11.dp),
        contentAlignment = Alignment.Center,
    ) {
        val cardShape = RoundedCornerShape(22.dp)
        val cardModifier = when (previewSettings.background) {
            Background.TRANSPARENT -> Modifier.fillMaxSize().clip(cardShape)
            Background.BLACK -> Modifier
                .fillMaxSize()
                .clip(cardShape)
                .background(GlassBackdrop.resolveSolidColor(context, previewSettings))
            Background.GLASS -> when (previewSettings.glassStyle) {
                GlassStyle.CLASSIC -> Modifier
                    .fillMaxSize()
                    .clip(cardShape)
                    .background(Color(previewSettings.glassColor or 0xFF000000.toInt()).copy(alpha = previewSettings.glassAmount))
                GlassStyle.LIQUID -> Modifier.fillMaxSize().clip(cardShape)
            }
        }

        Box(modifier = cardModifier) {
            glossyBitmap?.let { bmp ->
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                // Left column: faithful Wide Thin DayColumn (Leaf + temp/day + 2x15 dots + busy count + UT1/AQI/wind).
                Column(modifier = Modifier.weight(0.49f).fillMaxSize()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(
                            modifier = Modifier
                                .width(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.leafHeader)
                                    .padding(vertical = 1.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    monthText,
                                    color = palette.onLeaf,
                                    style = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Bold, platformStyle = noPad),
                                    maxLines = 1,
                                )
                            }
                            Text(
                                today.dayOfMonth.toString(),
                                color = Color(0xFF101418),
                                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, platformStyle = noPad),
                                modifier = Modifier.padding(vertical = 3.dp),
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.width(7.dp))
                        Column(Modifier.weight(1f)) {
                            if (previewSettings.showDots) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (previewSettings.showWeather) {
                                        Image(
                                            painter = painterResource(R.drawable.ic_sky_night),
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            sampleTemp,
                                            color = palette.ink,
                                            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, platformStyle = noPad),
                                            maxLines = 1,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Text(
                                        shortDay,
                                        color = palette.soft,
                                        style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, platformStyle = noPad),
                                        maxLines = 1,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                val dotSize = if (projected) 6.dp else 5.dp
                                val iconSize = if (projected) 7.5.dp else 6.5.dp
                                Column(verticalArrangement = Arrangement.spacedBy(if (projected) 1.5.dp else 2.5.dp)) {
                                    for (row in 0 until 2) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(if (projected) 0.8.dp else 1.5.dp),
                                        ) {
                                            for (col in 0 until 15) {
                                                val idx = row * 15 + col
                                                val isFlight = idx in sampleFlights
                                                val isBday = idx in sampleBirthdays
                                                when {
                                                    isFlight && previewSettings.flightMarkerStyle == FlightMarkerStyle.PLANE -> {
                                                        if (planeBmp != null) {
                                                            Image(planeBmp, contentDescription = null, modifier = Modifier.size(iconSize))
                                                        } else {
                                                            Image(
                                                                painter = painterResource(R.drawable.ic_dot_plane),
                                                                contentDescription = null,
                                                                colorFilter = ColorFilter.tint(palette.flight),
                                                                modifier = Modifier.size(iconSize),
                                                            )
                                                        }
                                                    }
                                                    isBday && previewSettings.birthdayStyle == BirthdayStyle.CAKE -> {
                                                        if (cakeBmp != null) {
                                                            Image(cakeBmp, contentDescription = null, modifier = Modifier.size(iconSize))
                                                        } else {
                                                            Image(
                                                                painter = painterResource(R.drawable.ic_dot_cake),
                                                                contentDescription = null,
                                                                colorFilter = ColorFilter.tint(palette.birthday),
                                                                modifier = Modifier.size(iconSize),
                                                            )
                                                        }
                                                    }
                                                    idx == 0 -> {
                                                        if (todayBmp != null) {
                                                            Image(todayBmp, contentDescription = null, modifier = Modifier.size(dotSize))
                                                        } else {
                                                            Image(
                                                                painter = painterResource(R.drawable.ic_dot_today),
                                                                contentDescription = null,
                                                                colorFilter = ColorFilter.tint(palette.ink),
                                                                modifier = Modifier.size(dotSize),
                                                            )
                                                        }
                                                    }
                                                    isFlight -> {
                                                        if (flightDotBmp != null) {
                                                            Image(flightDotBmp, contentDescription = null, modifier = Modifier.size(dotSize))
                                                        } else {
                                                            Box(Modifier.size(dotSize).clip(CircleShape).background(palette.flight))
                                                        }
                                                    }
                                                    isBday -> {
                                                        if (bdayDotBmp != null) {
                                                            Image(bdayDotBmp, contentDescription = null, modifier = Modifier.size(dotSize))
                                                        } else {
                                                            Box(Modifier.size(dotSize).clip(CircleShape).background(palette.birthday))
                                                        }
                                                    }
                                                    else -> {
                                                        val busy = idx in sampleBusy
                                                        val bmp = if (busy) busyDotBmp else quietDotBmp
                                                        if (bmp != null) {
                                                            Image(bmp, contentDescription = null, modifier = Modifier.size(dotSize))
                                                        } else {
                                                            Box(Modifier.size(dotSize).clip(CircleShape).background(if (busy) palette.busyDot else palette.dim))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (previewSettings.showWeather) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(
                                        painter = painterResource(R.drawable.ic_sky_night),
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        sampleTemp,
                                        color = palette.ink,
                                        style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, platformStyle = noPad),
                                        maxLines = 1,
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    fullDay,
                                    color = palette.soft,
                                    style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, platformStyle = noPad),
                                    maxLines = 1,
                                )
                            } else {
                                Text(
                                    fullDay,
                                    color = palette.ink,
                                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, platformStyle = noPad),
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(5.dp))
                    if (previewSettings.showDots) {
                        Text(
                            l.q(R.plurals.busy_days_ahead, 9, 9),
                            color = palette.accent,
                            style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, platformStyle = noPad),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else if (previewSettings.showWeather) {
                        Text(
                            sampleRange,
                            color = palette.accent,
                            style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, platformStyle = noPad),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    val showEnv = previewSettings.showAqi || previewSettings.showWind
                    if (previewSettings.showUt1 || showEnv) {
                        val sampleAqiColor = if (lightSurface) Color(0xFF9A6B00) else Color(0xFFFFD66B)
                        val sampleWind = if (previewSettings.tempUnit == TempUnit.FAHRENHEIT) {
                            if (previewSettings.showUt1) "NW 7" else "NW 7 mph"
                        } else {
                            if (previewSettings.showUt1) "NW 11" else "NW 11 km/h"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (previewSettings.showUt1) {
                                Text(
                                    text = "UT1 − UTC: −0.106 s",
                                    color = palette.soft,
                                    style = TextStyle(fontSize = 8.5.sp, platformStyle = noPad),
                                    maxLines = 1,
                                )
                            }
                            if (showEnv) {
                                if (previewSettings.showUt1) Spacer(Modifier.weight(1f))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (previewSettings.showAqi) {
                                        Text(
                                            "AQI 72",
                                            color = sampleAqiColor,
                                            style = TextStyle(fontSize = 8.5.sp, fontWeight = FontWeight.Bold, platformStyle = noPad),
                                            maxLines = 1,
                                        )
                                    }
                                    if (previewSettings.showWind) {
                                        Text(
                                            (if (previewSettings.showAqi) " · " else "") + sampleWind,
                                            color = palette.soft,
                                            style = TextStyle(fontSize = 8.5.sp, platformStyle = noPad),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.width(10.dp))

                // Right column: faithful Wide Thin flight card + scroll hint (or brief list when flight cards are off).
                if (previewSettings.contextCards) {
                    Column(
                        modifier = Modifier.weight(0.51f).fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.weight(1f))
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (cardBmp != null) {
                                Image(
                                    bitmap = cardBmp,
                                    contentDescription = null,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.matchParentSize(),
                                )
                            } else {
                                Box(
                                    Modifier
                                        .matchParentSize()
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(flightAccent.copy(alpha = if (lightSurface) 0.14f else 0.15f)),
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = if (cardBmp != null) 11.dp else 10.dp,
                                        end = if (cardBmp != null) 11.dp else 10.dp,
                                        top = 7.dp,
                                        bottom = if (cardBmp != null) 10.dp else 7.dp,
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Image(
                                            painter = painterResource(R.drawable.ic_plane),
                                            contentDescription = null,
                                            colorFilter = ColorFilter.tint(flightAccent),
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "FZ 442",
                                            color = flightAccent,
                                            style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Bold, platformStyle = noPad),
                                            maxLines = 1,
                                        )
                                    }
                                    Box(contentAlignment = Alignment.Center) {
                                        if (pillBmp != null) {
                                            Image(
                                                bitmap = pillBmp,
                                                contentDescription = null,
                                                contentScale = ContentScale.FillBounds,
                                                modifier = Modifier.matchParentSize(),
                                            )
                                        } else {
                                            Box(
                                                Modifier
                                                    .matchParentSize()
                                                    .clip(RoundedCornerShape(7.dp))
                                                    .background(flightAccent.copy(alpha = if (lightSurface) 0.20f else 0.24f)),
                                            )
                                        }
                                        Text(
                                            l.s(R.string.flight_soon),
                                            color = flightAccent,
                                            style = TextStyle(fontSize = 8.sp, fontWeight = FontWeight.Bold, platformStyle = noPad),
                                            maxLines = 1,
                                            modifier = Modifier.padding(
                                                start = if (pillBmp != null) 7.dp else 6.dp,
                                                end = if (pillBmp != null) 7.dp else 6.dp,
                                                top = 3.dp,
                                                bottom = if (pillBmp != null) 4.dp else 3.dp,
                                            ),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    l.s(R.string.preview_flight_title),
                                    color = palette.ink,
                                    style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Bold, platformStyle = noPad),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    l.s(R.string.flight_departs, "06:00") + " · " + l.s(R.string.in_hours_minutes, 1, 42),
                                    color = palette.soft,
                                    style = TextStyle(fontSize = 9.5.sp, platformStyle = noPad),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_chevron_down),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(palette.soft.copy(alpha = 0.78f)),
                                modifier = Modifier.size(9.dp),
                            )
                            Text(
                                l.q(R.plurals.upcoming_count, 8, 8),
                                color = palette.soft.copy(alpha = 0.78f),
                                style = TextStyle(fontSize = 8.5.sp, fontWeight = FontWeight.Medium, platformStyle = noPad),
                                maxLines = 1,
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.weight(0.51f).fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (previewSettings.summary != SummaryLength.OFF) {
                            Text(
                                l.s(R.string.preview_outlook),
                                color = palette.soft,
                                style = TextStyle(fontSize = 10.sp, lineHeight = 13.sp, platformStyle = noPad),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(5.dp))
                        }
                        Text(
                            l.q(R.plurals.headline_more, 2, l.s(R.string.headline_at, l.s(R.string.preview_headline_event), "10:00"), 2),
                            color = palette.ink,
                            style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, platformStyle = noPad),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(5.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (calIconBmp != null) {
                                Image(calIconBmp, contentDescription = null, modifier = Modifier.size(14.dp))
                            } else {
                                Image(
                                    painter = painterResource(R.drawable.ic_event),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(palette.soft),
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                            Spacer(Modifier.width(5.dp))
                            Column {
                                Text(
                                    l.s(R.string.preview_event),
                                    color = palette.ink,
                                    style = TextStyle(fontSize = 10.sp, platformStyle = noPad),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "$shortDay · 14:00",
                                    color = palette.soft,
                                    style = TextStyle(fontSize = 9.sp, platformStyle = noPad),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ThemeToneDialog(
    selected: ThemeTone,
    onSelect: (ThemeTone) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.android_theme_color)) },
        text = {
            Column(Modifier.selectableGroup()) {
                ThemeTone.entries.forEach { tone ->
                    val isSelected = tone == selected
                    val toneColor = remember(tone) { GlassBackdrop.resolveThemeColor(context, tone) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = { onSelect(tone) },
                            )
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = isSelected, onClick = null)
                        Spacer(Modifier.width(10.dp))
                        ColorSwatchCircle(toneColor)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(tone.label),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(tone.description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
fun ColorPickerDialog(
    title: String,
    initialArgb: Int,
    presets: List<ColorPreset>,
    themeColor: Color? = null,
    usingTheme: Boolean = false,
    onUseTheme: (() -> Unit)? = null,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialOpaque = initialArgb or 0xFF000000.toInt()
    val initHsv = remember(initialOpaque) {
        FloatArray(3).also { AColor.colorToHSV(initialOpaque, it) }
    }
    var hue by remember(initialOpaque) { mutableFloatStateOf(initHsv[0]) }
    var sat by remember(initialOpaque) { mutableFloatStateOf(initHsv[1]) }
    var value by remember(initialOpaque) { mutableFloatStateOf(initHsv[2]) }
    var hexInput by remember(initialOpaque) { mutableStateOf(GlassBackdrop.formatHex(initialOpaque)) }

    val currentArgb = AColor.HSVToColor(floatArrayOf(hue, sat, value)) or 0xFF000000.toInt()
    val currentColor = Color(currentArgb)
    val onPreview = if (currentColor.luminance() > 0.45f) Color(0xFF101418) else Color.White

    fun applyArgb(argb: Int) {
        val opaque = argb or 0xFF000000.toInt()
        val hsv = FloatArray(3)
        AColor.colorToHSV(opaque, hsv)
        hue = hsv[0]
        sat = hsv[1]
        value = hsv[2]
        hexInput = GlassBackdrop.formatHex(opaque)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (themeColor != null && onUseTheme != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (usingTheme) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                            )
                            .clickable(onClick = onUseTheme)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ColorSwatchCircle(themeColor)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.use_android_theme),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.dynamic_color),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (usingTheme) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(currentColor)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = GlassBackdrop.formatHex(currentArgb),
                        color = onPreview,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                // 2 rows of 6 preset swatches
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    presets.chunked(6).forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            rowPresets.forEach { preset ->
                                val opaque = preset.argb or 0xFF000000.toInt()
                                val selected = opaque == currentArgb
                                val swatchColor = Color(opaque)
                                val checkTint = if (swatchColor.luminance() > 0.45f) Color(0xFF101418) else Color.White
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape,
                                        )
                                        .clickable { applyArgb(opaque) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = stringResource(preset.name),
                                            tint = checkTint,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Custom HSV sliders
                HsvSliderRow(
                    label = stringResource(R.string.hue),
                    valueText = "${hue.roundToInt()}°",
                    value = hue,
                    valueRange = 0f..360f,
                    onValueChange = {
                        hue = it
                        hexInput = GlassBackdrop.formatHex(AColor.HSVToColor(floatArrayOf(hue, sat, value)))
                    },
                )
                HsvSliderRow(
                    label = stringResource(R.string.saturation),
                    valueText = "${(sat * 100).roundToInt()}%",
                    value = sat,
                    valueRange = 0f..1f,
                    onValueChange = {
                        sat = it
                        hexInput = GlassBackdrop.formatHex(AColor.HSVToColor(floatArrayOf(hue, sat, value)))
                    },
                )
                HsvSliderRow(
                    label = stringResource(R.string.brightness),
                    valueText = "${(value * 100).roundToInt()}%",
                    value = value,
                    valueRange = 0f..1f,
                    onValueChange = {
                        value = it
                        hexInput = GlassBackdrop.formatHex(AColor.HSVToColor(floatArrayOf(hue, sat, value)))
                    },
                )

                val cleanedHex = hexInput.trim().removePrefix("#")
                val hexValid = cleanedHex.length == 6 && cleanedHex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        hexInput = raw
                        val c = raw.trim().removePrefix("#")
                        if (c.length == 6) {
                            c.toIntOrNull(16)?.let { rgb ->
                                val hsv = FloatArray(3)
                                AColor.colorToHSV(rgb or 0xFF000000.toInt(), hsv)
                                hue = hsv[0]
                                sat = hsv[1]
                                value = hsv[2]
                            }
                        }
                    },
                    label = { Text(stringResource(R.string.hex_color)) },
                    singleLine = true,
                    isError = hexInput.isNotBlank() && !hexValid,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        confirmButton = {
            FilledTonalButton(onClick = { onConfirm(currentArgb) }) {
                Text(stringResource(R.string.action_apply))
            }
        },
    )
}

@Composable
private fun HsvSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
