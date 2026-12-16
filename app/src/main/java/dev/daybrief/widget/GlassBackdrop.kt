package dev.daybrief.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import androidx.annotation.DrawableRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import dev.daybrief.data.Background
import dev.daybrief.data.GlassStyle
import dev.daybrief.data.Settings
import dev.daybrief.data.ThemeTone
import kotlin.math.atan2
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
    val projectedGlass: Boolean = false,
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
            (tint.luminance() > 0.58f) && (st.glassAmount >= 0.62f)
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
        val projected = (st.background == Background.GLASS) && (st.glassStyle == GlassStyle.LIQUID)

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
                projectedGlass = projected,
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
                projectedGlass = projected,
            )
        }
    }

    /**
     * Renders a glossy curved glass widget backdrop driven by [tintArgb] and [amount]:
     * - Clear translucent interior so the wallpaper shows cleanly through the middle
     * - Soft off-center curved dome sheen for subtle convex glass volume
     * - Gaussian-blurred inner glass wall shadow + diagonal corner-peaking luminous bevel
     * - Delicate prismatic corner caustics and a razor-sharp specular ridge
     */
    fun renderGlossyGlass(
        widthDp: Float,
        heightDp: Float,
        tintArgb: Int,
        amount: Float,
        cornerRadiusDp: Float = 24f,
    ): Bitmap {
        val safeW = widthDp.coerceAtLeast(120f)
        val safeH = heightDp.coerceAtLeast(60f)
        val scale = (680f / max(safeW, safeH)).coerceIn(1.0f, 2.2f)
        val w = (safeW * scale).roundToInt().coerceAtLeast(64)
        val h = (safeH * scale).roundToInt().coerceAtLeast(32)
        val wf = w.toFloat()
        val hf = h.toFloat()
        val cx = wf * 0.5f
        val cy = hf * 0.5f
        val radius = (cornerRadiusDp * scale).coerceAtMost(minOf(wf, hf) * 0.48f)

        val bmp = createBitmap(w, h)
        val canvas = Canvas(bmp)
        val amt = amount.coerceIn(0.15f, 0.90f)
        val r = AColor.red(tintArgb)
        val g = AColor.green(tintArgb)
        val b = AColor.blue(tintArgb)
        val isLightTint = Color(tintArgb or 0xFF000000.toInt()).luminance() > 0.55f

        val (cornerStops, warmStops) = cornerSweepStops(cx, cy, radius)
        val fullRect = RectF(0f, 0f, wf, hf)
        val clipPath = Path().apply { addRoundRect(fullRect, radius, radius, Path.Direction.CW) }

        canvas.withClip(clipPath) {
            // 1. Clean translucent glass body (clearer center so the wallpaper breathes through).
            val bodyScale = if (isLightTint) 0.86f else 1.0f
            val topAlpha = ((amt * 0.44f * bodyScale) * 255f).roundToInt().coerceIn(12, 205)
            val midAlpha = ((amt * 0.56f * bodyScale) * 255f).roundToInt().coerceIn(16, 220)
            val botAlpha = ((amt * 0.70f * bodyScale) * 255f).roundToInt().coerceIn(20, 236)
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, hf,
                    intArrayOf(
                        AColor.argb(topAlpha, r, g, b),
                        AColor.argb(midAlpha, r, g, b),
                        AColor.argb(botAlpha, r, g, b),
                    ),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            drawRect(fullRect, bodyPaint)

            // 2. Soft off-center curved dome sheen (subtle convex volume without milky haze).
            val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    wf * 0.28f, -hf * 0.55f, max(wf * 0.72f, hf * 1.35f),
                    intArrayOf(
                        AColor.argb(28, 255, 255, 255),
                        AColor.argb(10, 255, 255, 255),
                        AColor.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            drawRect(fullRect, domePaint)

            // 3. Soft Gaussian-blurred inner glass wall shadow (curved meniscus depth inside the bevel).
            val shadowInset = 5.2f * scale
            val shadowRect = RectF(shadowInset, shadowInset, wf - shadowInset, hf - shadowInset)
            val shadowRadius = (radius - shadowInset).coerceAtLeast(1f)
            val shadowAlpha = if (isLightTint) 0.25f else 0.19f
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (3.4f * scale).coerceIn(2.4f, 7.2f)
                maskFilter = BlurMaskFilter((3.8f * scale).coerceIn(2.4f, 8.5f), BlurMaskFilter.Blur.NORMAL)
                shader = LinearGradient(
                    0f, 0f, 0f, hf,
                    AColor.argb((shadowAlpha * 0.35f * 255f).roundToInt(), 0, 0, 0),
                    AColor.argb((shadowAlpha * 255f).roundToInt(), 0, 0, 0),
                    Shader.TileMode.CLAMP,
                )
            }
            drawRoundRect(shadowRect, shadowRadius, shadowRadius, shadowPaint)

            // 4. Soft Gaussian-blurred anisotropic luminous bevel peaking at the curved corners
            //    with quieter straight vertical edges so the diagonal corners carry the specular light.
            val bevelInset = 2.0f * scale
            val bevelRect = RectF(bevelInset, bevelInset, wf - bevelInset, hf - bevelInset)
            val bevelRadius = (radius - bevelInset).coerceAtLeast(1f)
            val bevelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (3.5f * scale).coerceIn(2.6f, 7.6f)
                maskFilter = BlurMaskFilter((3.1f * scale).coerceIn(2.1f, 7.5f), BlurMaskFilter.Blur.NORMAL)
                shader = SweepGradient(
                    cx, cy,
                    intArrayOf(
                        AColor.argb(18, 255, 255, 255),  // right edge (quiet)
                        AColor.argb(110, 255, 255, 255), // bottom-right corner
                        AColor.argb(24, 255, 255, 255),  // bottom edge
                        AColor.argb(74, 255, 255, 255),  // bottom-left corner
                        AColor.argb(18, 255, 255, 255),  // left edge (quiet)
                        AColor.argb(128, 255, 255, 255), // top-left corner (primary key light)
                        AColor.argb(44, 255, 255, 255),  // top edge
                        AColor.argb(82, 255, 255, 255),  // top-right corner
                        AColor.argb(18, 255, 255, 255),  // wrap
                    ),
                    cornerStops,
                )
            }
            drawRoundRect(bevelRect, bevelRadius, bevelRadius, bevelPaint)

            // 5. Delicate softly blurred prismatic tint caustics hugging the curved corners.
            val coolInset = 2.3f * scale
            val coolRect = RectF(coolInset, coolInset, wf - coolInset, hf - coolInset)
            val coolRadius = (radius - coolInset).coerceAtLeast(1f)
            val coolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (2.1f * scale).coerceIn(1.6f, 4.6f)
                maskFilter = BlurMaskFilter((2.2f * scale).coerceIn(1.6f, 5.2f), BlurMaskFilter.Blur.NORMAL)
                shader = SweepGradient(
                    cx, cy,
                    intArrayOf(
                        AColor.TRANSPARENT,
                        AColor.argb(56, 115, 228, 255),
                        AColor.TRANSPARENT,
                        AColor.argb(28, 135, 215, 255),
                        AColor.TRANSPARENT,
                        AColor.argb(72, 115, 232, 255),
                        AColor.TRANSPARENT,
                        AColor.argb(34, 130, 220, 255),
                        AColor.TRANSPARENT,
                    ),
                    cornerStops,
                )
            }
            drawRoundRect(coolRect, coolRadius, coolRadius, coolPaint)

            val warmInset = 3.2f * scale
            val warmRect = RectF(warmInset, warmInset, wf - warmInset, hf - warmInset)
            val warmRadius = (radius - warmInset).coerceAtLeast(1f)
            val warmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (1.8f * scale).coerceIn(1.4f, 4.2f)
                maskFilter = BlurMaskFilter((2.4f * scale).coerceIn(1.8f, 5.5f), BlurMaskFilter.Blur.NORMAL)
                shader = SweepGradient(
                    cx, cy,
                    intArrayOf(
                        AColor.TRANSPARENT,
                        AColor.argb(38, 255, 195, 150),
                        AColor.TRANSPARENT,
                        AColor.argb(54, 255, 165, 215),
                        AColor.TRANSPARENT,
                        AColor.argb(34, 255, 185, 220),
                        AColor.TRANSPARENT,
                        AColor.argb(52, 255, 215, 155),
                        AColor.TRANSPARENT,
                    ),
                    warmStops,
                )
            }
            drawRoundRect(warmRect, warmRadius, warmRadius, warmPaint)

            // 6. Tight luminous top-edge & subtle bottom-edge internal rim bounce.
            val topBandH = (5.0f * scale).coerceAtMost(hf * 0.11f)
            val topBouncePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, topBandH,
                    AColor.argb(62, 255, 255, 255),
                    AColor.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
            }
            drawRect(0f, 0f, wf, topBandH, topBouncePaint)

            val botBandH = (3.8f * scale).coerceAtMost(hf * 0.08f)
            val botBouncePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, hf - botBandH, 0f, hf,
                    AColor.TRANSPARENT,
                    AColor.argb(32, 255, 255, 255),
                    Shader.TileMode.CLAMP,
                )
            }
            drawRect(0f, hf - botBandH, wf, hf, botBouncePaint)

            // 7. Razor-sharp unblurred specular ridge riding over the soft bevel (strongest on corners).
            val ridgeWidth = (1.0f * scale).coerceIn(1.0f, 2.2f)
            val ridgeInset = ridgeWidth * 0.65f
            val ridgeRect = RectF(ridgeInset, ridgeInset, wf - ridgeInset, hf - ridgeInset)
            val ridgeRadius = (radius - ridgeInset).coerceAtLeast(1f)
            val ridgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = ridgeWidth
                shader = SweepGradient(
                    cx, cy,
                    intArrayOf(
                        AColor.argb(34, 255, 255, 255),  // right edge (soft)
                        AColor.argb(176, 255, 255, 255), // bottom-right corner
                        AColor.argb(46, 255, 255, 255),  // bottom edge
                        AColor.argb(104, 255, 255, 255), // bottom-left corner
                        AColor.argb(34, 255, 255, 255),  // left edge (soft)
                        AColor.argb(228, 255, 255, 255), // top-left corner (brightest)
                        AColor.argb(108, 255, 255, 255), // top edge
                        AColor.argb(156, 255, 255, 255), // top-right corner
                        AColor.argb(34, 255, 255, 255),  // wrap
                    ),
                    cornerStops,
                )
            }
            drawRoundRect(ridgeRect, ridgeRadius, ridgeRadius, ridgePaint)

            // 8. Whisper-thin outer edge contour so bright corners stay crisp over light wallpapers.
            val outerEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (0.65f * scale).coerceIn(0.8f, 1.4f)
                color = AColor.argb(if (isLightTint) 66 else 46, 0, 0, 0)
            }
            drawRoundRect(fullRect, radius, radius, outerEdgePaint)
        }

        return bmp
    }

    /**
     * Renders an outward-projected 3D glass bead for the 30-day calendar dot grid (32x32 px):
     * soft down-right drop shadow, convex 3D dome shading, glossy upper-left droplet glint,
     * and a curved specular rim so each dot floats proud of the glass panel.
     */
    fun renderProjectedDot(colorArgb: Int, isQuiet: Boolean): Bitmap {
        val size = 32
        val bmp = createBitmap(size, size)
        val canvas = Canvas(bmp)
        val cx = 15.0f
        val cy = 14.2f
        val r = 11.8f

        // 1. Soft cast drop shadow beneath the bead.
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AColor.argb(if (isQuiet) 92 else 148, 0, 0, 0)
            maskFilter = BlurMaskFilter(2.5f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawCircle(cx + 1.1f, cy + 2.4f, r * 0.96f, shadowPaint)

        // 2. Convex 3D dome body.
        val alpha = if (isQuiet) (AColor.alpha(colorArgb)).coerceIn(72, 128) else 255
        val highlight = blendColor(colorArgb, AColor.WHITE, if (isQuiet) 0.58f else 0.44f, alpha)
        val mid = withAlpha(colorArgb, alpha)
        val shade = blendColor(colorArgb, AColor.BLACK, if (isQuiet) 0.28f else 0.34f, (alpha + 32).coerceAtMost(255))

        val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx - r * 0.30f, cy - r * 0.32f, r * 1.42f,
                intArrayOf(highlight, mid, shade),
                floatArrayOf(0f, 0.56f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, r, domePaint)

        // 3. Glossy upper-left specular catchlight droplet.
        val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx - r * 0.32f, cy - r * 0.35f, r * 0.48f,
                intArrayOf(
                    AColor.argb(if (isQuiet) 120 else 188, 255, 255, 255),
                    AColor.argb(if (isQuiet) 35 else 60, 255, 255, 255),
                    AColor.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, r, glintPaint)

        // 4. Curved outward specular rim (bright top-left lip, subtle bottom-right bounce).
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.15f
            shader = SweepGradient(
                cx, cy,
                intArrayOf(
                    AColor.argb(24, 255, 255, 255),
                    AColor.argb(if (isQuiet) 66 else 96, 255, 255, 255),  // bottom-right internal bounce
                    AColor.argb(26, 0, 0, 0),                              // bottom shadow edge
                    AColor.argb(46, 255, 255, 255),
                    AColor.argb(if (isQuiet) 150 else 218, 255, 255, 255), // top-left specular arc
                    AColor.argb(82, 255, 255, 255),
                    AColor.argb(24, 255, 255, 255),
                ),
                floatArrayOf(0f, 0.125f, 0.28f, 0.45f, 0.625f, 0.80f, 1f),
            )
        }
        canvas.drawCircle(cx, cy, r - 0.6f, rimPaint)

        return bmp
    }

    /**
     * Renders a small vector icon (plane, cake, today ring, event icon) with an outward-projected
     * drop shadow and delicate top-left embossed catchlight.
     */
    fun renderProjectedIcon(
        context: Context,
        @DrawableRes drawableRes: Int,
        tintArgb: Int,
        sizePx: Int = 40,
    ): Bitmap {
        val out = createBitmap(sizePx, sizePx)
        val drawable = AppCompatResources.getDrawable(context, drawableRes)?.mutate() ?: return out
        val pad = (sizePx * 0.12f).roundToInt().coerceAtLeast(3)
        val iconW = (sizePx - pad * 2).coerceAtLeast(8)

        // Render silhouette once so we can extract its alpha channel for an exact blurred drop shadow.
        val maskBmp = createBitmap(iconW, iconW)
        val maskCanvas = Canvas(maskBmp)
        drawable.setBounds(0, 0, iconW, iconW)
        drawable.colorFilter = PorterDuffColorFilter(AColor.WHITE, PorterDuff.Mode.SRC_IN)
        drawable.draw(maskCanvas)
        val alphaMask = maskBmp.extractAlpha()

        val canvas = Canvas(out)
        val left = pad.toFloat() - 0.5f
        val top = pad.toFloat() - 1.0f

        // 1. Soft down-right cast shadow.
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AColor.argb(165, 0, 0, 0)
            maskFilter = BlurMaskFilter((sizePx * 0.065f).coerceIn(1.8f, 3.6f), BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawBitmap(alphaMask, left + sizePx * 0.032f, top + sizePx * 0.065f, shadowPaint)

        // 2. Subtle top-left bevel catchlight peeking above the icon.
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AColor.argb(95, 255, 255, 255)
        }
        canvas.drawBitmap(alphaMask, left - 0.6f, top - 0.8f, highlightPaint)

        // 3. Crisp tinted icon on top.
        val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintArgb
        }
        canvas.drawBitmap(alphaMask, left, top, fgPaint)

        maskBmp.recycle()
        alphaMask.recycle()
        return out
    }

    /**
     * Renders an outward-projected 3D glass squircle tile (64x64 px) for agenda event icons:
     * soft elevation drop shadow underneath, convex raised glass cap, and bright top-left bevel rim.
     */
    fun renderProjectedTile(lightSurface: Boolean): Bitmap {
        val size = 64
        val bmp = createBitmap(size, size)
        val canvas = Canvas(bmp)
        val rect = RectF(2.5f, 2.0f, 61.5f, 57.0f)
        val radius = 15.0f
        val cx = rect.centerX()
        val cy = rect.centerY()

        // 1. Outer cast elevation shadow below the glass keycap (kept strictly inside bitmap bounds).
        val shadowRect = RectF(rect.left + 1.0f, rect.top + 2.8f, rect.right - 1.0f, rect.bottom + 2.8f)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AColor.argb(if (lightSurface) 82 else 150, 0, 0, 0)
            maskFilter = BlurMaskFilter(3.2f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRoundRect(shadowRect, radius, radius, shadowPaint)

        val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.withClip(clipPath) {
            // 2. Raised translucent glass keycap body (brighter top -> richer bottom).
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    rect.left, rect.top, rect.left, rect.bottom,
                    intArrayOf(
                        if (lightSurface) AColor.argb(185, 255, 255, 255) else AColor.argb(62, 255, 255, 255),
                        if (lightSurface) AColor.argb(125, 240, 244, 248) else AColor.argb(30, 255, 255, 255),
                        if (lightSurface) AColor.argb(95, 210, 218, 226) else AColor.argb(18, 12, 16, 22),
                    ),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            drawRect(rect, bodyPaint)

            // 3. Convex upper-left dome highlight.
            val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    rect.left + rect.width() * 0.25f, rect.top + rect.height() * 0.14f, rect.width() * 0.85f,
                    intArrayOf(
                        AColor.argb(if (lightSurface) 140 else 68, 255, 255, 255),
                        AColor.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            drawRect(rect, domePaint)

            // 4. Soft blurred inner bevel glow along top-left & bottom-right.
            val bevelRect = RectF(rect.left + 1.8f, rect.top + 1.8f, rect.right - 1.8f, rect.bottom - 1.8f)
            val bevelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.8f
                maskFilter = BlurMaskFilter(2.2f, BlurMaskFilter.Blur.NORMAL)
                shader = SweepGradient(
                    cx, cy,
                    intArrayOf(
                        AColor.argb(24, 255, 255, 255),
                        AColor.argb(74, 255, 255, 255),  // bottom-right bounce
                        AColor.argb(36, 0, 0, 0),        // lower edge shade
                        AColor.argb(56, 255, 255, 255),
                        AColor.argb(150, 255, 255, 255), // top-left bright bevel
                        AColor.argb(92, 255, 255, 255),  // top edge
                        AColor.argb(24, 255, 255, 255),
                    ),
                    floatArrayOf(0f, 0.125f, 0.27f, 0.45f, 0.625f, 0.78f, 1f),
                )
            }
            drawRoundRect(bevelRect, (radius - 1.8f).coerceAtLeast(1f), (radius - 1.8f).coerceAtLeast(1f), bevelPaint)

            // 5. Crisp specular ridge giving outward extruded lip definition.
            val rimRect = RectF(rect.left + 0.8f, rect.top + 0.8f, rect.right - 0.8f, rect.bottom - 0.8f)
            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.35f
                shader = SweepGradient(
                    cx, cy,
                    intArrayOf(
                        AColor.argb(46, 255, 255, 255),
                        AColor.argb(122, 255, 255, 255),
                        AColor.argb(54, 0, 0, 0),
                        AColor.argb(92, 255, 255, 255),
                        AColor.argb(if (lightSurface) 245 else 212, 255, 255, 255),
                        AColor.argb(148, 255, 255, 255),
                        AColor.argb(46, 255, 255, 255),
                    ),
                    floatArrayOf(0f, 0.125f, 0.27f, 0.45f, 0.625f, 0.78f, 1f),
                )
            }
            drawRoundRect(rimRect, (radius - 0.8f).coerceAtLeast(1f), (radius - 0.8f).coerceAtLeast(1f), rimPaint)
        }

        // 6. Subtle outer contour line.
        val contourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.85f
            color = AColor.argb(if (lightSurface) 58 else 72, 0, 0, 0)
        }
        canvas.drawRoundRect(rect, radius, radius, contourPaint)

        return bmp
    }

    /**
     * Renders an outward-projected 3D tinted glass capsule for FlightCard / CompactFlightStrip:
     * real outer drop shadow + colored ambient glow, convex top-lit tinted glass face,
     * soft inner bevel, and crisp corner-peaking specular ridge.
     */
    fun renderProjectedCard(
        widthDp: Float,
        heightDp: Float,
        accentArgb: Int,
        lightSurface: Boolean,
        cornerRadiusDp: Float = 16f,
    ): Bitmap {
        val safeW = widthDp.coerceAtLeast(110f)
        val safeH = heightDp.coerceAtLeast(46f)
        val scale = (380f / max(safeW, safeH)).coerceIn(1.2f, 2.2f)
        val w = (safeW * scale).roundToInt().coerceAtLeast(64)
        val h = (safeH * scale).roundToInt().coerceAtLeast(36)
        val bmp = createBitmap(w, h)
        val canvas = Canvas(bmp)

        val padSide = 1.2f * scale
        val padTop = 1.0f * scale
        val padBot = 4.2f * scale
        val cardRect = RectF(padSide, padTop, w - padSide, h - padBot)
        val radius = (cornerRadiusDp * scale).coerceAtMost(minOf(cardRect.width(), cardRect.height()) * 0.48f)
        val cx = cardRect.centerX()
        val cy = cardRect.centerY()
        val (cornerStops, _) = cornerSweepStops(cardRect.width() * 0.5f, cardRect.height() * 0.5f, radius)

        // 1. Soft outer cast elevation shadow + colored glow kept strictly inside bitmap bounds (no edge clipping).
        val shadowRect = RectF(
            cardRect.left + 1.0f * scale,
            cardRect.top + 1.8f * scale,
            cardRect.right - 1.0f * scale,
            cardRect.bottom + 1.8f * scale,
        )
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AColor.argb(if (lightSurface) 72 else 155, 0, 0, 0)
            maskFilter = BlurMaskFilter((2.1f * scale).coerceIn(1.6f, 4.6f), BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRoundRect(shadowRect, radius, radius, shadowPaint)

        val glowRect = RectF(
            cardRect.left + 0.8f * scale,
            cardRect.top + 0.8f * scale,
            cardRect.right - 0.8f * scale,
            cardRect.bottom + 1.0f * scale,
        )
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accentArgb, if (lightSurface) 24 else 38)
            maskFilter = BlurMaskFilter((1.9f * scale).coerceIn(1.5f, 4.2f), BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRoundRect(glowRect, radius, radius, glowPaint)

        val clipPath = Path().apply { addRoundRect(cardRect, radius, radius, Path.Direction.CW) }
        canvas.withClip(clipPath) {
            // 2. Convex top-lit translucent tinted glass body.
            val topFill = blendColor(
                accentArgb,
                AColor.WHITE,
                if (lightSurface) 0.52f else 0.20f,
                if (lightSurface) 74 else 68,
            )
            val midFill = withAlpha(accentArgb, if (lightSurface) 48 else 46)
            val botFill = blendColor(
                accentArgb,
                AColor.BLACK,
                if (lightSurface) 0.14f else 0.36f,
                if (lightSurface) 52 else 64,
            )
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cardRect.left, cardRect.top, cardRect.left, cardRect.bottom,
                    intArrayOf(topFill, midFill, botFill),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            drawRect(cardRect, bodyPaint)

            // 3. Soft curved upper-left convex dome sheen.
            val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cardRect.left + cardRect.width() * 0.25f,
                    cardRect.top - cardRect.height() * 0.28f,
                    max(cardRect.width() * 0.80f, cardRect.height() * 1.45f),
                    intArrayOf(
                        AColor.argb(if (lightSurface) 96 else 52, 255, 255, 255),
                        AColor.argb(if (lightSurface) 26 else 14, 255, 255, 255),
                        AColor.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            drawRect(cardRect, domePaint)

            // 4. Tight upper rim internal bounce + subtle bottom thickness shadow.
            val topBand = (4.5f * scale).coerceAtMost(cardRect.height() * 0.16f)
            val topBounce = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cardRect.left, cardRect.top, cardRect.left, cardRect.top + topBand,
                    AColor.argb(if (lightSurface) 115 else 68, 255, 255, 255),
                    AColor.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
            }
            drawRect(cardRect.left, cardRect.top, cardRect.right, cardRect.top + topBand, topBounce)

            val botBand = (5.0f * scale).coerceAtMost(cardRect.height() * 0.18f)
            val botShade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cardRect.left, cardRect.bottom - botBand, cardRect.left, cardRect.bottom,
                    AColor.TRANSPARENT,
                    AColor.argb(if (lightSurface) 34 else 62, 0, 0, 0),
                    Shader.TileMode.CLAMP,
                )
            }
            drawRect(cardRect.left, cardRect.bottom - botBand, cardRect.right, cardRect.bottom, botShade)

            // 5. Soft blurred accent-tinted luminous bevel hugging the raised perimeter.
            val bevelInset = 1.6f * scale
            val bevelRect = RectF(
                cardRect.left + bevelInset,
                cardRect.top + bevelInset,
                cardRect.right - bevelInset,
                cardRect.bottom - bevelInset,
            )
            val bevelRadius = (radius - bevelInset).coerceAtLeast(1f)
            val rimTint = blendColor(accentArgb, AColor.WHITE, 0.62f, 255)
            val bevelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (2.6f * scale).coerceIn(2.0f, 5.5f)
                maskFilter = BlurMaskFilter((2.2f * scale).coerceIn(1.6f, 5.2f), BlurMaskFilter.Blur.NORMAL)
                shader = SweepGradient(
                    cx, cy,
                    intArrayOf(
                        withAlpha(rimTint, 28),
                        withAlpha(rimTint, 112), // bottom-right bounce
                        withAlpha(rimTint, 30),
                        withAlpha(rimTint, 76),
                        withAlpha(rimTint, 34),
                        withAlpha(rimTint, 146), // top-left primary highlight
                        withAlpha(rimTint, 88),
                        withAlpha(rimTint, 96),
                        withAlpha(rimTint, 28),
                    ),
                    cornerStops,
                )
            }
            drawRoundRect(bevelRect, bevelRadius, bevelRadius, bevelPaint)

            // 6. Crisp outward-extruded specular ridge around the card lip.
            val ridgeW = (0.95f * scale).coerceIn(1.0f, 2.1f)
            val ridgeInset = ridgeW * 0.6f
            val ridgeRect = RectF(
                cardRect.left + ridgeInset,
                cardRect.top + ridgeInset,
                cardRect.right - ridgeInset,
                cardRect.bottom - ridgeInset,
            )
            val ridgeRadius = (radius - ridgeInset).coerceAtLeast(1f)
            val ridgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = ridgeW
                shader = SweepGradient(
                    cx, cy,
                    intArrayOf(
                        withAlpha(rimTint, 46),
                        withAlpha(rimTint, 152),
                        AColor.argb(46, 0, 0, 0),
                        withAlpha(rimTint, 98),
                        withAlpha(rimTint, 62),
                        AColor.argb(if (lightSurface) 240 else 218, 255, 255, 255),
                        withAlpha(rimTint, 156),
                        withAlpha(rimTint, 142),
                        withAlpha(rimTint, 46),
                    ),
                    cornerStops,
                )
            }
            drawRoundRect(ridgeRect, ridgeRadius, ridgeRadius, ridgePaint)
        }

        // 7. Crisp hairline outer edge for clean separation against any backdrop.
        val outerContour = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (0.6f * scale).coerceIn(0.75f, 1.3f)
            color = AColor.argb(if (lightSurface) 44 else 68, 0, 0, 0)
        }
        canvas.drawRoundRect(cardRect, radius, radius, outerContour)

        return bmp
    }

    /**
     * Renders an outward-projected raised glass pill for flight status badges and Now Playing bubbles.
     * Adapts pixel width to [widthDp]/[heightDp] so semicircular endcaps never stretch into ovals.
     */
    fun renderProjectedPill(
        accentArgb: Int,
        lightSurface: Boolean,
        widthDp: Float = 60f,
        heightDp: Float = 21f,
    ): Bitmap {
        val scale = 2.0f
        val w = (widthDp.coerceIn(48f, 210f) * scale).roundToInt()
        val h = (heightDp.coerceIn(18f, 32f) * scale).roundToInt()
        val bmp = createBitmap(w, h)
        val canvas = Canvas(bmp)
        val rect = RectF(2.5f, 2.0f, w - 2.5f, h - 5.0f)
        val radius = rect.height() * 0.5f

        // 1. Cast drop shadow onto the surface below (kept strictly inside bitmap bounds).
        val shadowRect = RectF(rect.left + 1.0f, rect.top + 2.0f, rect.right - 1.0f, rect.bottom + 2.0f)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AColor.argb(if (lightSurface) 62 else 128, 0, 0, 0)
            maskFilter = BlurMaskFilter(2.4f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRoundRect(shadowRect, radius, radius, shadowPaint)

        // 2. Convex top-lit glossy pill fill.
        val topFill = blendColor(accentArgb, AColor.WHITE, if (lightSurface) 0.45f else 0.25f, if (lightSurface) 95 else 92)
        val botFill = blendColor(accentArgb, AColor.BLACK, 0.20f, if (lightSurface) 68 else 64)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, rect.top, 0f, rect.bottom,
                topFill, botFill, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        // 3. Top-lit specular lip so the pill feels physically embossed.
        val rimTint = blendColor(accentArgb, AColor.WHITE, 0.72f, 255)
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.25f
            shader = LinearGradient(
                0f, rect.top, 0f, rect.bottom,
                withAlpha(rimTint, 215),
                withAlpha(rimTint, 52),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(
            RectF(rect.left + 0.7f, rect.top + 0.7f, rect.right - 0.7f, rect.bottom - 0.7f),
            radius - 0.7f,
            radius - 0.7f,
            rimPaint,
        )

        return bmp
    }

    /**
     * Renders a clean translucent rounded capsule for Now Playing bubbles on Classic/Solid/Transparent widgets.
     */
    fun renderFlatPill(
        accentArgb: Int,
        lightSurface: Boolean,
        widthDp: Float = 120f,
        heightDp: Float = 22f,
    ): Bitmap {
        val scale = 2.0f
        val w = (widthDp.coerceIn(48f, 210f) * scale).roundToInt()
        val h = (heightDp.coerceIn(18f, 32f) * scale).roundToInt()
        val bmp = createBitmap(w, h)
        val canvas = Canvas(bmp)
        val rect = RectF(1f, 1f, w - 1f, h - 1f)
        val radius = rect.height() * 0.5f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accentArgb, if (lightSurface) 48 else 52)
        }
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            color = withAlpha(accentArgb, if (lightSurface) 72 else 82)
        }
        canvas.drawRoundRect(
            RectF(rect.left + 0.6f, rect.top + 0.6f, rect.right - 0.6f, rect.bottom - 0.6f),
            radius - 0.6f,
            radius - 0.6f,
            borderPaint,
        )
        return bmp
    }

    private fun cornerSweepStops(halfW: Float, halfH: Float, radius: Float): Pair<FloatArray, FloatArray> {
        val cornerDx = (halfW - (radius * 0.293f)).coerceAtLeast(1f)
        val cornerDy = (halfH - (radius * 0.293f)).coerceAtLeast(1f)
        val cBR = (atan2(cornerDy.toDouble(), cornerDx.toDouble()) / (2.0 * Math.PI)).toFloat().coerceIn(0.03f, 0.22f)
        val cBL = 0.5f - cBR
        val cTL = 0.5f + cBR
        val cTR = 1.0f - cBR
        val cornerStops = floatArrayOf(0f, cBR, 0.25f, cBL, 0.50f, cTL, 0.75f, cTR, 1f)
        val shift = (cBR * 0.24f).coerceIn(0.008f, 0.025f)
        val warmStops = floatArrayOf(
            0f,
            (cBR + shift).coerceAtMost(0.24f),
            0.25f,
            (cBL - shift).coerceAtLeast(0.26f),
            0.50f,
            (cTL + shift).coerceAtMost(0.74f),
            0.75f,
            (cTR - shift).coerceAtLeast(0.76f),
            1f,
        )
        return cornerStops to warmStops
    }

    private fun withAlpha(argb: Int, alpha: Int): Int =
        AColor.argb(alpha.coerceIn(0, 255), AColor.red(argb), AColor.green(argb), AColor.blue(argb))

    private fun blendColor(baseArgb: Int, targetArgb: Int, ratio: Float, alpha: Int): Int {
        val t = ratio.coerceIn(0f, 1f)
        val r = (AColor.red(baseArgb) * (1f - t) + AColor.red(targetArgb) * t).roundToInt().coerceIn(0, 255)
        val g = (AColor.green(baseArgb) * (1f - t) + AColor.green(targetArgb) * t).roundToInt().coerceIn(0, 255)
        val b = (AColor.blue(baseArgb) * (1f - t) + AColor.blue(targetArgb) * t).roundToInt().coerceIn(0, 255)
        return AColor.argb(alpha.coerceIn(0, 255), r, g, b)
    }

    fun formatHex(argb: Int): String =
        String.format("#%06X", argb and 0x00FFFFFF)
}
