package com.example.weather.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import com.example.ui.theme.skyMoodGradientColors
import com.example.weather.model.SkyMood
import com.example.weather.model.WidgetShapeStyle
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Renders crisp, Binder-safe anti-aliased widget background bitmaps matching
 * Samsung One UI 9 oval/pill, Soft Squircle, Classic Rounded, and Circle/Pebble shapes
 * across all themes (Light, Dark, Liquid Glass, and dynamic weather gradients).
 */
object WidgetShapeRenderer {

    enum class BackgroundTheme {
        LIGHT, DARK, LIQUID_GLASS, WEATHER_GRADIENT
    }

    fun renderBackgroundBitmap(
        shape: WidgetShapeStyle,
        theme: BackgroundTheme,
        mood: SkyMood,
        tier: WidgetLayoutTier,
        widgetWidthDp: Int,
        widgetHeightDp: Int,
        temperatureC: Double? = null
    ): Bitmap {
        val (defaultW, defaultH) = when (tier) {
            WidgetLayoutTier.COMPACT -> 160 to 72
            WidgetLayoutTier.SMALL, WidgetLayoutTier.DUAL_SMALL -> 170 to 170
            WidgetLayoutTier.MEDIUM, WidgetLayoutTier.DUAL_MEDIUM -> 320 to 150
            WidgetLayoutTier.LARGE -> 320 to 235
            WidgetLayoutTier.EXTRA_LARGE -> 320 to 310
        }
        val refW = if (widgetWidthDp > 40) widgetWidthDp else defaultW
        val refH = if (widgetHeightDp > 30) widgetHeightDp else defaultH

        // Scale to crisp but Binder-safe pixel dimensions (max side 360px -> <= 520 KB ARGB_8888)
        val maxSide = 360f
        val scale = min(maxSide / refW.toFloat(), maxSide / refH.toFloat()).coerceIn(1.0f, 2.2f)
        val bmpW = (refW * scale).roundToInt().coerceIn(120, 360)
        val bmpH = (refH * scale).roundToInt().coerceIn(72, 360)

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val inset = 2f
        val rect = RectF(inset, inset, bmpW - inset, bmpH - inset)
        val shortSide = min(rect.width(), rect.height())

        val cornerRadius = computeCornerRadius(shape, tier, shortSide, scale)

        val (startColor, centerColor, endColor, strokeColor) = resolveGradientColors(theme, mood, temperatureC)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f, 0f,
                rect.width() * 0.45f, rect.height(),
                intArrayOf(startColor, centerColor, endColor),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, fillPaint)

        // Subtle One UI / Liquid Glass specular highlight sheen in upper area
        if (theme == BackgroundTheme.LIQUID_GLASS || theme == BackgroundTheme.WEATHER_GRADIENT) {
            val sheenAlpha = if (theme == BackgroundTheme.LIQUID_GLASS) 64 else 38
            val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = RadialGradient(
                    rect.width() * 0.25f,
                    rect.height() * 0.08f,
                    shortSide * 0.95f,
                    Color.argb(sheenAlpha, 255, 255, 255),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, sheenPaint)
        }

        // Crisp anti-aliased hairline specular rim
        val strokeWidth = if (theme == BackgroundTheme.LIQUID_GLASS) 2.4f else 1.8f
        val strokeRect = RectF(
            inset + strokeWidth / 2f,
            inset + strokeWidth / 2f,
            bmpW - inset - strokeWidth / 2f,
            bmpH - inset - strokeWidth / 2f
        )
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            color = strokeColor
        }
        canvas.drawRoundRect(strokeRect, cornerRadius, cornerRadius, strokePaint)

        return bitmap
    }

    /**
     * Applies shape-aware safe padding to [com.example.R.id.widget_content] so text,
     * icons, and inner forecast panels never bleed past curved widget corners.
     */
    fun applySafeContentPadding(
        context: android.content.Context,
        views: android.widget.RemoteViews,
        shape: WidgetShapeStyle,
        tier: WidgetLayoutTier
    ) {
        val (padHDp, padVDp) = when {
            tier == WidgetLayoutTier.COMPACT -> when (shape) {
                WidgetShapeStyle.ONE_UI_OVAL, WidgetShapeStyle.CIRCLE_PEBBLE -> 20 to 8
                else -> 16 to 8
            }
            shape == WidgetShapeStyle.CIRCLE_PEBBLE -> when (tier) {
                WidgetLayoutTier.MEDIUM, WidgetLayoutTier.DUAL_MEDIUM -> 22 to 15
                else -> 22 to 17
            }
            shape == WidgetShapeStyle.ONE_UI_OVAL -> when (tier) {
                WidgetLayoutTier.MEDIUM, WidgetLayoutTier.DUAL_MEDIUM -> 18 to 14
                else -> 18 to 16
            }
            else -> when (tier) {
                WidgetLayoutTier.MEDIUM, WidgetLayoutTier.DUAL_MEDIUM -> 16 to 13
                else -> 16 to 15
            }
        }
        val density = context.resources.displayMetrics.density
        val padHPx = (padHDp * density).roundToInt()
        val padVPx = (padVDp * density).roundToInt()
        views.setViewPadding(com.example.R.id.widget_content, padHPx, padVPx, padHPx, padVPx)
    }

    private fun computeCornerRadius(
        shape: WidgetShapeStyle,
        tier: WidgetLayoutTier,
        shortSide: Float,
        scale: Float
    ): Float {
        return when (shape) {
            WidgetShapeStyle.ONE_UI_OVAL -> when (tier) {
                WidgetLayoutTier.COMPACT -> shortSide * 0.50f                         // Sleek pill capsule (single-row content)
                WidgetLayoutTier.SMALL, WidgetLayoutTier.DUAL_SMALL -> min(shortSide * 0.22f, 28f * scale)
                WidgetLayoutTier.MEDIUM, WidgetLayoutTier.DUAL_MEDIUM -> min(shortSide * 0.22f, 28f * scale)
                WidgetLayoutTier.LARGE -> min(shortSide * 0.16f, 28f * scale)
                WidgetLayoutTier.EXTRA_LARGE -> min(shortSide * 0.14f, 28f * scale)
            }
            WidgetShapeStyle.CIRCLE_PEBBLE -> when (tier) {
                WidgetLayoutTier.COMPACT -> shortSide * 0.50f                         // Full stadium capsule
                WidgetLayoutTier.SMALL, WidgetLayoutTier.DUAL_SMALL -> min(shortSide * 0.28f, 36f * scale)
                WidgetLayoutTier.MEDIUM, WidgetLayoutTier.DUAL_MEDIUM -> min(shortSide * 0.26f, 34f * scale)
                WidgetLayoutTier.LARGE -> min(shortSide * 0.20f, 34f * scale)
                WidgetLayoutTier.EXTRA_LARGE -> min(shortSide * 0.18f, 34f * scale)
            }
            WidgetShapeStyle.SQUIRCLE -> when (tier) {
                WidgetLayoutTier.COMPACT -> shortSide * 0.34f
                else -> min(shortSide * 0.18f, 22f * scale)
            }
            WidgetShapeStyle.ROUNDED -> when (tier) {
                WidgetLayoutTier.COMPACT -> shortSide * 0.24f
                else -> min(shortSide * 0.12f, 16f * scale)
            }
        }
    }

    private data class GradientSpec(
        val start: Int,
        val center: Int,
        val end: Int,
        val stroke: Int
    )

    private fun blendArgb(a: Int, b: Int, t: Float, alphaOverride: Int = 255): Int {
        val f = t.coerceIn(0f, 1f)
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * f).roundToInt().coerceIn(0, 255)
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * f).roundToInt().coerceIn(0, 255)
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).roundToInt().coerceIn(0, 255)
        return Color.argb(alphaOverride, r, g, bl)
    }

    private fun resolveGradientColors(
        theme: BackgroundTheme,
        mood: SkyMood,
        temperatureC: Double?
    ): GradientSpec {
        val (topC, midC, botC) = skyMoodGradientColors(mood, temperatureC)
        val topArgb = topC.toArgb()
        val midArgb = midC.toArgb()
        val botArgb = botC.toArgb()

        return when (theme) {
            BackgroundTheme.LIGHT -> GradientSpec(
                start = blendArgb(topArgb, Color.WHITE, 0.54f),
                center = blendArgb(midArgb, Color.WHITE, 0.64f),
                end = blendArgb(botArgb, Color.WHITE, 0.72f),
                stroke = blendArgb(topArgb, Color.WHITE, 0.45f)
            )
            BackgroundTheme.DARK -> GradientSpec(
                start = blendArgb(Color.parseColor("#0B1018"), topArgb, 0.40f),
                center = blendArgb(Color.parseColor("#080C14"), midArgb, 0.28f),
                end = blendArgb(Color.parseColor("#05080F"), botArgb, 0.20f),
                stroke = Color.parseColor("#52FFFFFF")
            )
            BackgroundTheme.LIQUID_GLASS -> GradientSpec(
                start = Color.argb(208, Color.red(topArgb), Color.green(topArgb), Color.blue(topArgb)),
                center = Color.argb(196, Color.red(midArgb), Color.green(midArgb), Color.blue(midArgb)),
                end = Color.argb(208, Color.red(botArgb), Color.green(botArgb), Color.blue(botArgb)),
                stroke = Color.parseColor("#82FFFFFF")
            )
            BackgroundTheme.WEATHER_GRADIENT -> GradientSpec(
                start = topArgb,
                center = midArgb,
                end = botArgb,
                stroke = Color.parseColor("#4DFFFFFF")
            )
        }
    }
}
