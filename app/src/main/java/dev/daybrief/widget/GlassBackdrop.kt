package dev.daybrief.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.daybrief.data.Background
import dev.daybrief.data.Settings
import dev.daybrief.data.ThemeTone
import kotlin.math.max
import kotlin.math.roundToInt
import android.graphics.Color as AColor

data class WidgetPalette(
    val ink: Color,
    val soft: Color,
    val accent: Color,
    val busyDot: Color,
    val birthday: Color,
    val flight: Color,
    val dim: Color,
    val leafHeader: Color,
    val onLeaf: Color,
)

object GlassBackdrop {
    fun resolveThemeColor(context: Context, tone: ThemeTone): Color {
        val isNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val scheme = if (isNight) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        return when (tone) {
            ThemeTone.SURFACE -> if (isNight) scheme.surfaceContainer else scheme.surfaceContainerHigh
            ThemeTone.PRIMARY -> scheme.primaryContainer
            ThemeTone.SECONDARY -> scheme.secondaryContainer
            ThemeTone.TERTIARY -> scheme.tertiaryContainer
        }
    }

    fun resolveSolidColor(context: Context, st: Settings): Color =
        if (st.solidUseTheme) resolveThemeColor(context, st.solidThemeTone)
        else Color(st.solidColor or 0xFF000000.toInt())

    fun isLightSurface(context: Context, st: Settings): Boolean = when (st.background) {
        Background.TRANSPARENT -> false
        Background.BLACK -> resolveSolidColor(context, st).luminance() > 0.45f
        Background.GLASS -> {
            val tint = Color(st.glassColor or 0xFF000000.toInt())
            tint.luminance() > 0.58f && st.glassAmount >= 0.62f
        }
    }

    fun resolveThemeDotColor(context: Context, lightSurface: Boolean): Color =
        if (lightSurface) dynamicLightColorScheme(context).primary
        else dynamicDarkColorScheme(context).primary

    fun resolveThemeBirthdayColor(context: Context, lightSurface: Boolean): Color =
        if (lightSurface) dynamicLightColorScheme(context).tertiary
        else dynamicDarkColorScheme(context).tertiary

    fun resolveThemeFlightColor(context: Context, lightSurface: Boolean): Color =
        if (lightSurface) dynamicLightColorScheme(context).secondary
        else dynamicDarkColorScheme(context).secondary

    fun paletteFor(context: Context, st: Settings): WidgetPalette {
        val light = isLightSurface(context, st)
        val darkScheme = dynamicDarkColorScheme(context)
        val lightScheme = dynamicLightColorScheme(context)
        val busyDot = if (st.dotUseTheme) {
            if (light) lightScheme.primary else darkScheme.primary
        } else {
            Color(st.dotColor or 0xFF000000.toInt())
        }
        val birthday = if (st.birthdayUseTheme) {
            if (light) lightScheme.tertiary else darkScheme.tertiary
        } else {
            Color(st.birthdayColor or 0xFF000000.toInt())
        }
        val flight = if (st.flightUseTheme) {
            if (light) lightScheme.secondary else darkScheme.secondary
        } else {
            Color(st.flightColor or 0xFF000000.toInt())
        }
        val leafHeader = if (st.dotUseTheme) darkScheme.primary else busyDot
        val onLeaf = if (leafHeader.luminance() > 0.45f) darkScheme.onPrimary else Color.White

        return if (light) {
            WidgetPalette(
                ink = Color(0xFF101418),
                soft = Color(0xFF3E4750),
                accent = busyDot,
                busyDot = busyDot,
                birthday = birthday,
                flight = flight,
                dim = Color(0x36000000),
                leafHeader = leafHeader,
                onLeaf = onLeaf,
            )
        } else {
            WidgetPalette(
                ink = Color.White,
                soft = Color(0xFFD6DADF),
                accent = busyDot,
                busyDot = busyDot,
                birthday = birthday,
                flight = flight,
                dim = Color(0x47FFFFFF),
                leafHeader = leafHeader,
                onLeaf = onLeaf,
            )
        }
    }

    /**
     * Renders an iOS-style glossy "Liquid Glass" backdrop driven by the chosen index of refraction [ior]
     * (1.00 Air -> 1.33 Water -> 1.50 Glass -> 1.77 Sapphire -> 2.42 Diamond):
     * - Schlick Fresnel reflectance F0 = ((n - 1) / (n + 1))^2 scales specular rim and caustic brilliance
     * - Chromatic dispersion offset (cool cyan vs warm rose/amber bezel split) widens with higher IOR
     * - Inner total-internal-reflection meniscus deepens with IOR while keeping the center tint clean.
     */
    fun renderLiquidGlass(
        widthDp: Float,
        heightDp: Float,
        tintArgb: Int,
        amount: Float,
        ior: Float = 1.50f,
        cornerRadiusDp: Float = 24f,
    ): Bitmap {
        val safeW = widthDp.coerceAtLeast(120f)
        val safeH = heightDp.coerceAtLeast(60f)
        val scale = (720f / max(safeW, safeH)).coerceIn(1.0f, 2.2f)
        val w = (safeW * scale).roundToInt().coerceAtLeast(64)
        val h = (safeH * scale).roundToInt().coerceAtLeast(32)
        val radius = (cornerRadiusDp * scale).coerceAtMost(minOf(w, h) * 0.48f)

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val amt = amount.coerceIn(0.15f, 0.90f)
        val n = ior.coerceIn(1.00f, 2.42f)
        val r = AColor.red(tintArgb)
        val g = AColor.green(tintArgb)
        val b = AColor.blue(tintArgb)

        // Normalized optical strength: 0.0 at n=1.00 (Air), 1.0 at n=1.50 (Glass), ~2.0 at n=2.42 (Diamond).
        val f0 = ((n - 1f) / (n + 1f)).let { it * it }
        val fresnel = (kotlin.math.sqrt(f0) / 0.20f).coerceIn(0f, 2.15f)
        val dispersion = ((n - 1.00f) / 0.50f).coerceIn(0f, 2.84f)

        val fullRect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val clipPath = Path().apply { addRoundRect(fullRect, radius, radius, Path.Direction.CW) }

        canvas.save()
        canvas.clipPath(clipPath)

        // 1. Clean, transparent tinted glass interior.
        val topAlpha = ((amt * 0.58f) * 255f).roundToInt().coerceIn(16, 220)
        val botAlpha = ((amt * 0.74f) * 255f).roundToInt().coerceIn(22, 238)
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                AColor.argb(topAlpha, r, g, b),
                AColor.argb(botAlpha, r, g, b),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(fullRect, bodyPaint)

        if (fresnel > 0.01f) {
            // 2. Subtle diagonal crystal sheen across the pane scaled by Fresnel reflectance.
            val sheenAlpha = (0.055f * fresnel).coerceAtMost(0.14f)
            val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    w * 0.08f, 0f, w * 0.62f, h.toFloat(),
                    intArrayOf(
                        AColor.TRANSPARENT,
                        AColor.argb((sheenAlpha * 255f).roundToInt(), 255, 255, 255),
                        AColor.argb((sheenAlpha * 0.35f * 255f).roundToInt(), 255, 255, 255),
                        AColor.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.30f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(fullRect, sheenPaint)

            // 3. Curved top & bottom internal caustic highlights.
            val topKissH = (h * (0.12f + 0.04f * fresnel.coerceAtMost(1.8f))).coerceAtMost(24f * scale)
            val topPeak = ((0.14f + amt * 0.04f) * fresnel).coerceIn(0f, 0.36f)
            val topKissPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, topKissH,
                    intArrayOf(
                        AColor.argb((topPeak * 255f).roundToInt(), 255, 255, 255),
                        AColor.argb((topPeak * 0.25f * 255f).roundToInt(), 255, 255, 255),
                        AColor.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), topKissH, topKissPaint)

            val botKissH = (h * (0.09f + 0.03f * fresnel.coerceAtMost(1.8f))).coerceAtMost(18f * scale)
            val botPeak = (0.085f * fresnel).coerceIn(0f, 0.22f)
            val botKissPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, h - botKissH, 0f, h.toFloat(),
                    AColor.TRANSPARENT,
                    AColor.argb((botPeak * 255f).roundToInt(), 255, 255, 255),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, h - botKissH, w.toFloat(), h.toFloat(), botKissPaint)

            // 4. Total-internal-reflection meniscus groove (inset widens & deepens as IOR increases).
            val grooveInset = (3.4f + 1.3f * dispersion.coerceAtMost(2.5f)) * scale
            val grooveRect = RectF(grooveInset, grooveInset, w - grooveInset, h - grooveInset)
            val grooveRadius = (radius - grooveInset).coerceAtLeast(1f)
            val grooveAlpha = (0.14f * fresnel).coerceAtMost(0.32f)
            val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = ((1.5f + 0.4f * fresnel) * scale).coerceIn(1.4f, 4.4f)
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        AColor.argb((grooveAlpha * 0.35f * 255f).roundToInt(), 0, 0, 0),
                        AColor.argb((grooveAlpha * 255f).roundToInt(), 0, 0, 0),
                        AColor.argb((grooveAlpha * 1.15f * 255f).roundToInt().coerceAtMost(95), 0, 0, 0),
                        AColor.argb((grooveAlpha * 0.50f * 255f).roundToInt(), 0, 0, 0),
                    ),
                    floatArrayOf(0f, 0.35f, 0.70f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(grooveRect, grooveRadius, grooveRadius, groovePaint)

            // 5. Chromatic dispersion along the curved bezel (cyan vs amber/rose split widens with IOR).
            val coolInset = (1.6f + 0.6f * dispersion.coerceAtMost(2.5f)) * scale
            val coolRect = RectF(coolInset, coolInset, w - coolInset, h - coolInset)
            val coolRadius = (radius - coolInset).coerceAtLeast(1f)
            val coolPeak = (0.26f * fresnel).coerceAtMost(0.58f)
            val coolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = ((1.4f + 0.55f * fresnel) * scale).coerceIn(1.4f, 4.8f)
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        AColor.argb((coolPeak * 255f).roundToInt(), 120, 220, 255),
                        AColor.argb((coolPeak * 0.14f * 255f).roundToInt(), 120, 220, 255),
                        AColor.argb((coolPeak * 0.08f * 255f).roundToInt(), 120, 220, 255),
                        AColor.argb((coolPeak * 0.58f * 255f).roundToInt(), 135, 225, 255),
                    ),
                    floatArrayOf(0f, 0.28f, 0.72f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(coolRect, coolRadius, coolRadius, coolPaint)

            val warmInset = (1.9f + 1.15f * dispersion.coerceAtMost(2.5f)) * scale
            val warmRect = RectF(warmInset, warmInset, w - warmInset, h - warmInset)
            val warmRadius = (radius - warmInset).coerceAtLeast(1f)
            val warmPeak = (0.20f * fresnel).coerceAtMost(0.48f)
            val warmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = ((1.2f + 0.45f * fresnel) * scale).coerceIn(1.2f, 4.2f)
                shader = LinearGradient(
                    0f, h.toFloat(), w.toFloat(), 0f,
                    intArrayOf(
                        AColor.argb((warmPeak * 0.90f * 255f).roundToInt(), 255, 175, 210),
                        AColor.argb((warmPeak * 0.14f * 255f).roundToInt(), 255, 200, 175),
                        AColor.argb((warmPeak * 0.14f * 255f).roundToInt(), 255, 200, 175),
                        AColor.argb((warmPeak * 255f).roundToInt(), 255, 215, 160),
                    ),
                    floatArrayOf(0f, 0.30f, 0.70f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(warmRect, warmRadius, warmRadius, warmPaint)

            // 6. Specular Fresnel rim stroke.
            val rimWidth = ((1.0f + 0.25f * fresnel) * scale).coerceIn(1.1f, 3.2f)
            val rimInset = rimWidth * 0.65f
            val rimRect = RectF(rimInset, rimInset, w - rimInset, h - rimInset)
            val rimRadius = (radius - rimInset).coerceAtLeast(1f)
            val rimTop = (0.72f * fresnel).coerceIn(0f, 0.96f)
            val rimMid = (0.15f * fresnel).coerceIn(0f, 0.34f)
            val rimBot = (0.50f * fresnel).coerceIn(0f, 0.82f)
            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = rimWidth
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        AColor.argb((rimTop * 255f).roundToInt(), 255, 255, 255),
                        AColor.argb((rimMid * 255f).roundToInt(), 255, 255, 255),
                        AColor.argb((rimMid * 0.8f * 255f).roundToInt(), 255, 255, 255),
                        AColor.argb((rimBot * 255f).roundToInt(), 255, 255, 255),
                    ),
                    floatArrayOf(0f, 0.24f, 0.76f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(rimRect, rimRadius, rimRadius, rimPaint)
        }

        canvas.restore()
        return bmp
    }

    fun formatHex(argb: Int): String =
        String.format("#%06X", argb and 0x00FFFFFF)
}
