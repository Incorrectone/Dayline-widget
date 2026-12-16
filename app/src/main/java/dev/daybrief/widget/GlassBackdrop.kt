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
    val dim: Color,
    val onLeaf: Color,
)

private val DARK_PALETTE = WidgetPalette(
    ink = Color.White,
    soft = Color(0xFFD6DADF),
    accent = Color(0xFFA9F0D0),
    dim = Color(0x47FFFFFF),
    onLeaf = Color(0xFF0B3B2D),
)

private val LIGHT_PALETTE = WidgetPalette(
    ink = Color(0xFF101418),
    soft = Color(0xFF3E4750),
    accent = Color(0xFF0B6B4F),
    dim = Color(0x36000000),
    onLeaf = Color(0xFF0B3B2D),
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

    fun paletteFor(context: Context, st: Settings): WidgetPalette = when (st.background) {
        Background.TRANSPARENT -> DARK_PALETTE
        Background.BLACK -> {
            val bg = resolveSolidColor(context, st)
            if (bg.luminance() > 0.45f) LIGHT_PALETTE else DARK_PALETTE
        }
        Background.GLASS -> {
            val tint = Color(st.glassColor or 0xFF000000.toInt())
            if (tint.luminance() > 0.58f && st.glassAmount >= 0.62f) LIGHT_PALETTE else DARK_PALETTE
        }
    }

    /**
     * Renders an iOS-style glossy "Liquid Glass" backdrop: crystal-clear translucent tint
     * in the center (no muddy fog), a tight curved top-edge highlight, and a crisp
     * directional specular rim hugging the rounded bezel.
     * Sized proportionally to the widget while capping the longest edge for safe RemoteViews IPC memory.
     */
    fun renderLiquidGlass(
        widthDp: Float,
        heightDp: Float,
        tintArgb: Int,
        amount: Float,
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
        val r = AColor.red(tintArgb)
        val g = AColor.green(tintArgb)
        val b = AColor.blue(tintArgb)

        val fullRect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val clipPath = Path().apply { addRoundRect(fullRect, radius, radius, Path.Direction.CW) }

        canvas.save()
        canvas.clipPath(clipPath)

        // 1. Clean, transparent tinted glass interior (minimal vertical shift so color stays pure, never muddy gray).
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

        // 2. Whisper-subtle diagonal crystal sheen across the pane (never milky; adds optical glass depth).
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                w * 0.08f, 0f, w * 0.62f, h.toFloat(),
                intArrayOf(
                    AColor.TRANSPARENT,
                    AColor.argb((0.06f * 255f).roundToInt(), 255, 255, 255),
                    AColor.argb((0.02f * 255f).roundToInt(), 255, 255, 255),
                    AColor.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.30f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(fullRect, sheenPaint)

        // 3. Tight curved top & bottom internal caustic highlights (light refracting along upper/lower lens edges).
        val topKissH = (h * 0.14f).coerceAtMost(18f * scale)
        val topKissPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, topKissH,
                intArrayOf(
                    AColor.argb(((0.16f + amt * 0.04f) * 255f).roundToInt().coerceIn(0, 255), 255, 255, 255),
                    AColor.argb((0.04f * 255f).roundToInt(), 255, 255, 255),
                    AColor.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), topKissH, topKissPaint)

        val botKissH = (h * 0.11f).coerceAtMost(14f * scale)
        val botKissPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, h - botKissH, 0f, h.toFloat(),
                AColor.TRANSPARENT,
                AColor.argb((0.09f * 255f).roundToInt(), 255, 255, 255),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, h - botKissH, w.toFloat(), h.toFloat(), botKissPaint)

        // 4. Inner bezel total-internal-reflection groove (subtle dark meniscus separating curved edge from flat center).
        val grooveInset = 4.6f * scale
        val grooveRect = RectF(grooveInset, grooveInset, w - grooveInset, h - grooveInset)
        val grooveRadius = (radius - grooveInset).coerceAtLeast(1f)
        val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.8f * scale).coerceIn(1.5f, 3.6f)
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(
                    AColor.argb((0.05f * 255f).roundToInt(), 0, 0, 0),
                    AColor.argb((0.14f * 255f).roundToInt(), 0, 0, 0),
                    AColor.argb((0.16f * 255f).roundToInt(), 0, 0, 0),
                    AColor.argb((0.07f * 255f).roundToInt(), 0, 0, 0),
                ),
                floatArrayOf(0f, 0.35f, 0.70f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(grooveRect, grooveRadius, grooveRadius, groovePaint)

        // 5. Subtle chromatic dispersion along the curved bezel (cool cyan vs warm amber/rose optical refraction).
        val coolInset = 2.1f * scale
        val coolRect = RectF(coolInset, coolInset, w - coolInset, h - coolInset)
        val coolRadius = (radius - coolInset).coerceAtLeast(1f)
        val coolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.8f * scale).coerceIn(1.6f, 3.6f)
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(
                    AColor.argb((0.28f * 255f).roundToInt(), 125, 220, 255),
                    AColor.argb((0.04f * 255f).roundToInt(), 125, 220, 255),
                    AColor.argb((0.02f * 255f).roundToInt(), 125, 220, 255),
                    AColor.argb((0.16f * 255f).roundToInt(), 135, 225, 255),
                ),
                floatArrayOf(0f, 0.28f, 0.72f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(coolRect, coolRadius, coolRadius, coolPaint)

        val warmInset = 2.9f * scale
        val warmRect = RectF(warmInset, warmInset, w - warmInset, h - warmInset)
        val warmRadius = (radius - warmInset).coerceAtLeast(1f)
        val warmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.5f * scale).coerceIn(1.3f, 3.0f)
            shader = LinearGradient(
                0f, h.toFloat(), w.toFloat(), 0f,
                intArrayOf(
                    AColor.argb((0.18f * 255f).roundToInt(), 255, 185, 210),
                    AColor.argb((0.03f * 255f).roundToInt(), 255, 200, 175),
                    AColor.argb((0.03f * 255f).roundToInt(), 255, 200, 175),
                    AColor.argb((0.20f * 255f).roundToInt(), 255, 215, 165),
                ),
                floatArrayOf(0f, 0.30f, 0.70f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(warmRect, warmRadius, warmRadius, warmPaint)

        // 6. Razor-sharp Liquid Glass specular rim (bright catchlights at top-left & bottom-right corners).
        val rimWidth = (1.2f * scale).coerceIn(1.2f, 2.5f)
        val rimInset = rimWidth * 0.65f
        val rimRect = RectF(rimInset, rimInset, w - rimInset, h - rimInset)
        val rimRadius = (radius - rimInset).coerceAtLeast(1f)
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = rimWidth
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(
                    AColor.argb((0.76f * 255f).roundToInt(), 255, 255, 255),
                    AColor.argb((0.16f * 255f).roundToInt(), 255, 255, 255),
                    AColor.argb((0.12f * 255f).roundToInt(), 255, 255, 255),
                    AColor.argb((0.54f * 255f).roundToInt(), 255, 255, 255),
                ),
                floatArrayOf(0f, 0.24f, 0.76f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rimRect, rimRadius, rimRadius, rimPaint)

        canvas.restore()
        return bmp
    }

    fun formatHex(argb: Int): String =
        String.format("#%06X", argb and 0x00FFFFFF)
}
