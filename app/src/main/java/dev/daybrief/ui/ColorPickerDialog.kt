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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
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
import dev.daybrief.data.TempUnit
import dev.daybrief.data.ThemeTone
import dev.daybrief.widget.GlassBackdrop
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import android.graphics.Color as AColor

data class ColorPreset(val name: String, val argb: Int)

val SOLID_COLOR_PRESETS = listOf(
    ColorPreset("Pure Black", 0xFF000000.toInt()),
    ColorPreset("Obsidian", 0xFF101418.toInt()),
    ColorPreset("Charcoal", 0xFF1E2229.toInt()),
    ColorPreset("Midnight", 0xFF0F1B33.toInt()),
    ColorPreset("Deep Forest", 0xFF0D241C.toInt()),
    ColorPreset("Deep Teal", 0xFF0E2429.toInt()),
    ColorPreset("Deep Plum", 0xFF22152E.toInt()),
    ColorPreset("Burgundy", 0xFF2B1219.toInt()),
    ColorPreset("Espresso", 0xFF241A14.toInt()),
    ColorPreset("Slate", 0xFF2D333B.toInt()),
    ColorPreset("Soft Mist", 0xFFE8EDF2.toInt()),
    ColorPreset("Warm Paper", 0xFFF3EFE6.toInt()),
)

val GLASS_COLOR_PRESETS = listOf(
    ColorPreset("Dark Slate", 0xFF101418.toInt()),
    ColorPreset("Pure Black", 0xFF000000.toInt()),
    ColorPreset("Frosted White", 0xFFFFFFFF.toInt()),
    ColorPreset("Ice Blue", 0xFF7EB8F0.toInt()),
    ColorPreset("Mint Glass", 0xFFA9F0D0.toInt()),
    ColorPreset("Deep Ocean", 0xFF0F2942.toInt()),
    ColorPreset("Emerald", 0xFF0B3B2D.toInt()),
    ColorPreset("Indigo", 0xFF1E1B4B.toInt()),
    ColorPreset("Amethyst", 0xFF3B1D5E.toInt()),
    ColorPreset("Rose Tint", 0xFF4A1D35.toInt()),
    ColorPreset("Amber Smoke", 0xFF3D2612.toInt()),
    ColorPreset("Graphite", 0xFF2B303A.toInt()),
)

val ACCENT_COLOR_PRESETS = listOf(
    ColorPreset("Mint", 0xFFA9F0D0.toInt()),
    ColorPreset("Rose", 0xFFFFB4C8.toInt()),
    ColorPreset("Coral", 0xFFFFB4A2.toInt()),
    ColorPreset("Gold", 0xFFFFD166.toInt()),
    ColorPreset("Sky", 0xFF8EC5FC.toInt()),
    ColorPreset("Lavender", 0xFFD0BCFF.toInt()),
    ColorPreset("Aqua", 0xFF7CE8E1.toInt()),
    ColorPreset("Lime", 0xFFC5E86C.toInt()),
    ColorPreset("Tangerine", 0xFFFFAB76.toInt()),
    ColorPreset("Periwinkle", 0xFFA5B4FC.toInt()),
    ColorPreset("Ruby", 0xFFF28B82.toInt()),
    ColorPreset("White", 0xFFFFFFFF.toInt()),
)

fun presetNameOrHex(argb: Int, presets: List<ColorPreset>): String {
    val opaque = argb or 0xFF000000.toInt()
    val match = presets.firstOrNull { (it.argb or 0xFF000000.toInt()) == opaque }
    return if (match != null) "${match.name} · ${GlassBackdrop.formatHex(opaque)}" else GlassBackdrop.formatHex(opaque)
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
 * Live preview strip of the active Solid or Tinted Glass background over a subtle wallpaper gradient,
 * so Classic vs Liquid Glass, color, and amount updates are immediately visible while tuning.
 */
@Composable
fun BackgroundPreviewCard(
    settings: Settings,
    liveGlassAmount: Float,
    liveGlassIor: Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val previewSettings = settings.copy(glassAmount = liveGlassAmount, glassIor = liveGlassIor)
    val palette = GlassBackdrop.paletteFor(context, previewSettings)
    val today = remember { LocalDate.now() }
    val monthText = remember(today) { DateTimeFormatter.ofPattern("MMM", Locale.getDefault()).format(today) }

    val liquidBitmap = if (previewSettings.background == Background.GLASS && previewSettings.glassStyle == GlassStyle.LIQUID) {
        remember(previewSettings.glassColor, previewSettings.glassAmount, previewSettings.glassIor) {
            GlassBackdrop.renderLiquidGlass(
                widthDp = 320f,
                heightDp = 92f,
                tintArgb = previewSettings.glassColor,
                amount = previewSettings.glassAmount,
                ior = previewSettings.glassIor,
                cornerRadiusDp = 22f,
            ).asImageBitmap()
        }
    } else {
        null
    }

    val wallpaperBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF1D3557),
            Color(0xFF457B9D),
            Color(0xFF6D3B6E),
            Color(0xFFE07A5F),
        ),
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(116.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(wallpaperBrush)
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val cardShape = RoundedCornerShape(20.dp)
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
            if (liquidBitmap != null) {
                Image(
                    bitmap = liquidBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .width(38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color.White),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.leafHeader),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(monthText, color = palette.onLeaf, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        today.dayOfMonth.toString(),
                        color = Color(0xFF101418),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 1.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = when (previewSettings.background) {
                            Background.GLASS -> if (previewSettings.glassStyle == GlassStyle.LIQUID) {
                                String.format(
                                    Locale.US,
                                    "Liquid Glass · %d%% · n=%.2f",
                                    (previewSettings.glassAmount * 100).roundToInt(),
                                    previewSettings.glassIor,
                                )
                            } else {
                                "Classic · ${(previewSettings.glassAmount * 100).roundToInt()}%"
                            }
                            Background.BLACK -> if (previewSettings.solidUseTheme) {
                                "Android theme · ${previewSettings.solidThemeTone.label}"
                            } else {
                                "Solid · ${GlassBackdrop.formatHex(previewSettings.solidColor)}"
                            }
                            Background.TRANSPARENT -> "Transparent"
                        },
                        color = palette.ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        val sampleTemp = when (previewSettings.tempUnit) {
                            TempUnit.CELSIUS -> "12°C"
                            TempUnit.FAHRENHEIT -> "54°F"
                            TempUnit.KELVIN -> "285 K"
                        }
                        Text(
                            text = "$sampleTemp ·",
                            color = palette.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Box(Modifier.size(6.dp).clip(CircleShape).background(palette.busyDot))
                        Box(Modifier.size(6.dp).clip(CircleShape).background(palette.dim))
                        if (previewSettings.birthdayStyle == BirthdayStyle.CAKE) {
                            Image(
                                painter = painterResource(R.drawable.ic_dot_cake),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(palette.birthday),
                                modifier = Modifier.size(9.dp),
                            )
                        } else {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(palette.birthday))
                        }
                        if (previewSettings.flightMarkerStyle == FlightMarkerStyle.PLANE) {
                            Image(
                                painter = painterResource(R.drawable.ic_dot_plane),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(palette.flight),
                                modifier = Modifier.size(9.dp),
                            )
                        } else {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(palette.flight))
                        }
                        Box(Modifier.size(6.dp).clip(CircleShape).background(palette.busyDot))
                    }
                    Text(
                        text = "UT1 − UTC −0.105 s",
                        color = palette.soft,
                        fontSize = 9.sp,
                        maxLines = 1,
                    )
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
        title = { Text("Android theme color") },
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
                                text = tone.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = tone.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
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
                                text = "Use Android theme",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Dynamic Material You color",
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
                                            contentDescription = preset.name,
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
                    label = "Hue",
                    valueText = "${hue.roundToInt()}°",
                    value = hue,
                    valueRange = 0f..360f,
                    onValueChange = {
                        hue = it
                        hexInput = GlassBackdrop.formatHex(AColor.HSVToColor(floatArrayOf(hue, sat, value)))
                    },
                )
                HsvSliderRow(
                    label = "Saturation",
                    valueText = "${(sat * 100).roundToInt()}%",
                    value = sat,
                    valueRange = 0f..1f,
                    onValueChange = {
                        sat = it
                        hexInput = GlassBackdrop.formatHex(AColor.HSVToColor(floatArrayOf(hue, sat, value)))
                    },
                )
                HsvSliderRow(
                    label = "Brightness",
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
                    label = { Text("Hex color") },
                    singleLine = true,
                    isError = hexInput.isNotBlank() && !hexValid,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            FilledTonalButton(onClick = { onConfirm(currentArgb) }) {
                Text("Apply")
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
