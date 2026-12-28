package com.example.weather.astronomy

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Photorealistic 3D Lunar Sphere Renderer powered by a high-resolution photographic Full Moon
 * surface texture (R.drawable.img_moon_surface_1797379917318) combined with multi-scale 3x3
 * Sobel crater & mountain micro-bump normals, physically modeled 3D spherical Sun lighting,
 * Lommel-Seeliger lunar regolith scattering, grazing terminator crater relief shadows,
 * limb darkening, cool atmospheric Earthshine, and 100% transparent exterior alpha.
 *
 * Works identically in Jetpack Compose AND native Android App Widgets (Binder-safe Bitmaps).
 */
object LunarSphereRenderer {

    private class SurfaceCache(val size: Int) {
        val albedoR = FloatArray(size * size)
        val albedoG = FloatArray(size * size)
        val albedoB = FloatArray(size * size)
        val nx = FloatArray(size * size)
        val ny = FloatArray(size * size)
        val nz = FloatArray(size * size)
        val mask = FloatArray(size * size) // anti-aliased circular disc coverage 0..1
    }

    @Volatile
    private var croppedSourceTexture: Bitmap? = null
    private val textureLock = Any()

    private val surfaceCaches = ConcurrentHashMap<Int, SurfaceCache>()
    private val renderedBitmapCache = ConcurrentHashMap<String, Bitmap>()

    /**
     * Decodes and tightly center-crops the bundled NASA-grade Full Moon photograph once,
     * removing any black border so the photographic lunar limb aligns to r = 1.0 exactly.
     */
    private fun getOrDecodeMoonTexture(context: Context?): Bitmap? {
        croppedSourceTexture?.let { return it }
        if (context == null) return null

        synchronized(textureLock) {
            croppedSourceTexture?.let { return it }
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.img_moon_surface_1797379917318, opts)
            }.getOrNull() ?: return null

            // Auto-detect exact bounding circle of the Moon disc against the pitch-black background
            val w = raw.width
            val h = raw.height
            var minX = w
            var maxX = 0
            var minY = h
            var maxY = 0
            val step = max(1, min(w, h) / 256)
            val threshold = 18

            for (y in 0 until h step step) {
                for (x in 0 until w step step) {
                    val p = raw.getPixel(x, y)
                    val lum = (AndroidColor.red(p) + AndroidColor.green(p) + AndroidColor.blue(p)) / 3
                    if (lum > threshold) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }

            val cropped = if (maxX > minX + w / 4 && maxY > minY + h / 4) {
                val cx = (minX + maxX) / 2
                val cy = (minY + maxY) / 2
                // Slight 0.6% inset ensures zero dark outer halo pixels sneak inside r = 1.0
                val halfSpan = (min(maxX - minX, maxY - minY) * 0.494f).roundToInt().coerceAtLeast(32)
                val left = (cx - halfSpan).coerceIn(0, w - 1)
                val top = (cy - halfSpan).coerceIn(0, h - 1)
                val side = min(halfSpan * 2, min(w - left, h - top)).coerceAtLeast(32)
                val square = Bitmap.createBitmap(raw, left, top, side, side)
                val normalized = Bitmap.createScaledBitmap(square, 640, 640, true)
                if (square !== raw) square.recycle()
                if (raw !== normalized) raw.recycle()
                normalized
            } else {
                val normalized = Bitmap.createScaledBitmap(raw, 640, 640, true)
                if (raw !== normalized) raw.recycle()
                normalized
            }

            croppedSourceTexture = cropped
            return cropped
        }
    }

    private fun getOrBuildSurface(context: Context?, size: Int): SurfaceCache {
        val hasTex = croppedSourceTexture != null || context != null
        val cacheKey = if (hasTex) size else -size
        surfaceCaches[cacheKey]?.let { return it }

        val srcTex = getOrDecodeMoonTexture(context)
        val cache = SurfaceCache(size)
        val lumaBuf = FloatArray(size * size)
        val radiusPx = size * 0.482f
        val half = size * 0.5f

        val scaledTex = srcTex?.let { tex ->
            val diameter = (radiusPx * 2f).roundToInt().coerceAtLeast(16)
            Bitmap.createScaledBitmap(tex, diameter, diameter, true)
        }
        val texSize = scaledTex?.width ?: 0
        val texPixels = if (scaledTex != null) {
            IntArray(texSize * texSize).also { scaledTex.getPixels(it, 0, texSize, 0, 0, texSize, texSize) }
        } else null
        scaledTex?.recycle()

        for (py in 0 until size) {
            val y = (py + 0.5f - half) / radiusPx
            for (px in 0 until size) {
                val x = (px + 0.5f - half) / radiusPx
                val r2 = x * x + y * y
                val idx = py * size + px

                val distPx = sqrt(r2) * radiusPx
                val edgeCoverage = (radiusPx + 0.90f - distPx).coerceIn(0f, 1f)
                cache.mask[idx] = edgeCoverage
                if (edgeCoverage <= 0f) continue

                if (texPixels != null && texSize > 0) {
                    val tx = ((x * 0.5f + 0.5f) * (texSize - 1)).roundToInt().coerceIn(0, texSize - 1)
                    val ty = ((y * 0.5f + 0.5f) * (texSize - 1)).roundToInt().coerceAtLeast(0).coerceAtMost(texSize - 1)
                    val p = texPixels[ty * texSize + tx]
                    // Convert photographic albedo to linear-ish reflectance with crisp highland/maria separation
                    val r = (AndroidColor.red(p) / 255f).pow(1.10f)
                    val g = (AndroidColor.green(p) / 255f).pow(1.10f)
                    val b = (AndroidColor.blue(p) / 255f).pow(1.10f)
                    val lum = (0.299f * r + 0.587f * g + 0.114f * b)
                    val boost = if (lum < 0.085f) 0.085f / max(lum, 0.01f) else 1f
                    cache.albedoR[idx] = (r * boost).coerceIn(0.07f, 1f)
                    cache.albedoG[idx] = (g * boost).coerceIn(0.07f, 1f)
                    cache.albedoB[idx] = (b * boost).coerceIn(0.07f, 1f)
                    lumaBuf[idx] = lum
                } else {
                    val fallback = (0.55f + 0.12f * sin(x * 7f) * cos(y * 7f)).coerceIn(0.25f, 0.90f)
                    cache.albedoR[idx] = fallback
                    cache.albedoG[idx] = fallback
                    cache.albedoB[idx] = fallback * 0.97f
                    lumaBuf[idx] = fallback
                }
            }
        }

        // Compute 3D sphere normals perturbed by multi-scale 3x3 Sobel luminance gradients from
        // the real NASA Moon photograph so craters and lunar mountain ranges cast crisp relief shadows
        // along the moving terminator!
        val fineBump = if (size >= 240) 0.50f else if (size >= 140) 0.40f else 0.26f
        val macroBump = if (size >= 240) 0.34f else 0.20f
        for (py in 0 until size) {
            val y = (py + 0.5f - half) / radiusPx
            val ym1 = (py - 1).coerceAtLeast(0)
            val yp1 = (py + 1).coerceAtMost(size - 1)
            val ym2 = (py - 2).coerceAtLeast(0)
            val yp2 = (py + 2).coerceAtMost(size - 1)
            for (px in 0 until size) {
                val idx = py * size + px
                if (cache.mask[idx] <= 0f) continue
                val x = (px + 0.5f - half) / radiusPx
                val r2 = (x * x + y * y).coerceAtMost(0.9999f)
                val z = sqrt(1f - r2)

                val xm1 = (px - 1).coerceAtLeast(0)
                val xp1 = (px + 1).coerceAtMost(size - 1)
                val xm2 = (px - 2).coerceAtLeast(0)
                val xp2 = (px + 2).coerceAtMost(size - 1)

                // 3x3 Sobel kernel for fine crater rims
                val tl = lumaBuf[ym1 * size + xm1]
                val tc = lumaBuf[ym1 * size + px]
                val tr = lumaBuf[ym1 * size + xp1]
                val ml = lumaBuf[py * size + xm1]
                val mr = lumaBuf[py * size + xp1]
                val bl = lumaBuf[yp1 * size + xm1]
                val bc = lumaBuf[yp1 * size + px]
                val br = lumaBuf[yp1 * size + xp1]

                val sobelX = (tr + 2f * mr + br) - (tl + 2f * ml + bl)
                val sobelY = (bl + 2f * bc + br) - (tl + 2f * tc + tr)

                // 2-pixel macro ridge gradient for lunar highlands & crater basins
                val ridgeX = lumaBuf[py * size + xp2] - lumaBuf[py * size + xm2]
                val ridgeY = lumaBuf[yp2 * size + px] - lumaBuf[ym2 * size + px]

                // Fade micro-bump near extreme limb to keep circular silhouette razor-smooth
                val rimFade = z.coerceIn(0.14f, 1f)
                val gx = (sobelX * fineBump + ridgeX * macroBump) * rimFade
                val gy = (sobelY * fineBump + ridgeY * macroBump) * rimFade

                var nx = x - gx
                var ny = y - gy
                var nz = z
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
                nx /= len
                ny /= len
                nz /= len

                cache.nx[idx] = nx
                cache.ny[idx] = ny
                cache.nz[idx] = nz
            }
        }

        surfaceCaches[cacheKey] = cache
        return cache
    }

    /**
     * Renders a crisp, transparent-background, photorealistic 3D Moon Bitmap for the exact
     * phaseAngleDeg (0..360) and observer latitude (automatically flips waxing/waning orientation
     * in the Southern Hemisphere).
     */
    fun renderMoonBitmap(
        phaseAngleDeg: Double,
        sizePx: Int = 240,
        latitudeDeg: Double = 35.0,
        earthshineStrength: Float = 0.135f,
        context: Context? = null
    ): Bitmap {
        val safeSize = sizePx.coerceIn(36, 420)
        val quantizedAngle = (((phaseAngleDeg % 360.0) + 360.0) % 360.0).roundToInt() % 360
        val hemi = if (latitudeDeg < 0.0) "S" else "N"
        val hasTex = (croppedSourceTexture != null || context != null)
        val cacheKey = "${safeSize}_${quantizedAngle}_${hemi}_${(earthshineStrength * 100).roundToInt()}_$hasTex"
        renderedBitmapCache[cacheKey]?.let { return it }

        val surface = getOrBuildSurface(context, safeSize)
        val pixels = IntArray(safeSize * safeSize)

        // Exact 3D solar direction vector L from Sun-Moon elongation angle:
        // 0° (New Moon): Sun behind Moon (0, 0, -1)
        // 90° (First Quarter): Sun to the right (+1, 0, 0) in Northern Hemisphere
        // 180° (Full Moon): Sun directly in front (0, 0, +1)
        // 270° (Last Quarter): Sun to the left (-1, 0, 0) in Northern Hemisphere
        val phaseRad = quantizedAngle * PI / 180.0
        val hemiSign = if (latitudeDeg < 0.0) -1.0 else 1.0
        val lx = (sin(phaseRad) * hemiSign).toFloat()
        val ly = (-0.08f * sin(phaseRad)).toFloat()
        val lz = (-cos(phaseRad)).toFloat()
        val lLen = sqrt(lx * lx + ly * ly + lz * lz).coerceAtLeast(0.0001f)
        val sunX = lx / lLen
        val sunY = ly / lLen
        val sunZ = lz / lLen

        val radiusPx = safeSize * 0.482f
        val half = safeSize * 0.5f

        for (py in 0 until safeSize) {
            val dy = (py + 0.5f - half) / radiusPx
            for (px in 0 until safeSize) {
                val idx = py * safeSize + px
                val cov = surface.mask[idx]
                if (cov <= 0f) continue

                val dx = (px + 0.5f - half) / radiusPx
                val r2 = (dx * dx + dy * dy).coerceAtMost(0.9999f)
                val sz = sqrt(1f - r2) // true geometric sphere normal Z

                val nx = surface.nx[idx]
                val ny = surface.ny[idx]
                val nz = surface.nz[idx]

                // Geometric sphere dot product defines the true physical terminator curve
                val macroDot = dx * sunX + dy * sunY + sz * sunZ
                // Perturbed normal dot product creates realistic crater rim highlights & shadows near terminator
                val detailDot = nx * sunX + ny * sunY + nz * sunZ

                // Smooth physical terminator penumbra
                val penumbra = ((macroDot + 0.044f) / 0.136f).coerceIn(0f, 1f)
                val smoothTerminator = penumbra * penumbra * (3f - 2f * penumbra)

                // Grazing crater & mountain relief intensifies right along the lunar terminator
                val terminatorBand = (1f - abs(macroDot) * 1.90f).coerceIn(0f, 1f)
                val relief = ((detailDot - macroDot) * (1.14f + terminatorBand * 2.15f)).coerceIn(-0.54f, 0.68f)

                // Lommel-Seeliger dusty regolith reflectance: keeps lit disc luminous right up to the bright limb
                val clampedMacro = macroDot.coerceAtLeast(0f)
                val lommel = if (clampedMacro > 0f) {
                    (clampedMacro / (clampedMacro + sz * 0.42f + 0.14f)) * 1.50f
                } else 0f
                val diffuse = (clampedMacro * 0.22f + lommel * 0.78f + relief * 0.56f).coerceAtLeast(0f)
                val litRadiance = diffuse * smoothTerminator

                // Spherical limb darkening + whisper-soft lit limb edge sheen for true 3D volume
                val limb = 0.76f + 0.24f * sz.pow(0.32f)
                val litRimSheen = (1f - sz).pow(2.9f) * smoothTerminator * 0.13f

                // Realistic cool-silver Earthshine on the unilluminated hemisphere so lunar maria &
                // craters remain subtly visible in shadow rather than collapsing to flat black
                val earthshine = earthshineStrength * (1f - smoothTerminator * 0.86f) * (0.66f + 0.34f * sz)

                val aR = surface.albedoR[idx]
                val aG = surface.albedoG[idx]
                val aB = surface.albedoB[idx]

                val outR = (aR * (litRadiance * 1.18f + earthshine * 0.82f) * limb + litRimSheen * 0.97f).coerceIn(0f, 1f)
                val outG = (aG * (litRadiance * 1.17f + earthshine * 0.92f) * limb + litRimSheen * 0.99f).coerceIn(0f, 1f)
                val outB = (aB * (litRadiance * 1.14f + earthshine * 1.12f) * limb + litRimSheen * 1.04f).coerceIn(0f, 1f)

                val rByte = (outR.pow(0.84f) * 255f).roundToInt().coerceIn(0, 255)
                val gByte = (outG.pow(0.84f) * 255f).roundToInt().coerceIn(0, 255)
                val bByte = (outB.pow(0.84f) * 255f).roundToInt().coerceIn(0, 255)

                // Sunlit side is 100% opaque; shadowed hemisphere gently blends with Earth's foreground
                // atmosphere (never looking like an artificial pitch-black sticker over sunset/blue skies)
                val atmosphericAlpha = (0.54f + 0.46f * smoothTerminator).coerceIn(0.54f, 1f)
                val aByte = (cov * atmosphericAlpha * 255f).roundToInt().coerceIn(0, 255)

                pixels[idx] = AndroidColor.argb(aByte, rByte, gByte, bByte)
            }
        }

        val bitmap = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, safeSize, 0, 0, safeSize, safeSize)

        if (renderedBitmapCache.size > 140) {
            renderedBitmapCache.clear()
        }
        renderedBitmapCache[cacheKey] = bitmap
        return bitmap
    }
}

/**
 * Reusable Compose component displaying the photorealistic 3D Moon shaded from the bundled
 * high-resolution lunar surface photograph over a 100% transparent background.
 *
 * Features shortest-arc spring phase transitions (smooth across New Moon 359° -> 0°),
 * zero-lag scroll-wheel scrubbing, optional whisper-soft atmospheric moonlight halo
 * scaled to current illumination, and optional gentle living libration animation.
 */
@Composable
fun RealisticMoonSphere(
    phaseAngleDeg: Double,
    latitudeDeg: Double = 35.0,
    size: Dp = 120.dp,
    renderPx: Int = 220,
    showStarryBackdrop: Boolean = false,
    showAtmosphericGlow: Boolean = false,
    subtleFloatMotion: Boolean = false,
    rotationDeg: Float = 0f,
    animateTransitions: Boolean = true,
    contentDescription: String = "Current Moon phase",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // Unwrap phaseAngleDeg continuously so transitions across 0°/360° always take the shortest path
    val targetAngleState = remember { mutableFloatStateOf(phaseAngleDeg.toFloat()) }
    val normalizedTarget = (((phaseAngleDeg % 360.0) + 360.0) % 360.0).toFloat()
    val currentMod = (((targetAngleState.floatValue % 360f) + 360f) % 360f)
    var delta = normalizedTarget - currentMod
    if (delta > 180f) delta -= 360f
    if (delta < -180f) delta += 360f
    val computedTarget = targetAngleState.floatValue + if (abs(delta) > 0.01f) delta else 0f
    if (computedTarget != targetAngleState.floatValue) {
        targetAngleState.floatValue = computedTarget
    }

    val effectiveAngle: Double
    val baseRotationDeg: Float
    if (animateTransitions) {
        val animatedAngle by animateFloatAsState(
            targetValue = targetAngleState.floatValue,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
            label = "moon_phase_angle"
        )
        val animatedRotation by animateFloatAsState(
            targetValue = rotationDeg,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
            label = "moon_sky_rotation"
        )
        effectiveAngle = animatedAngle.toDouble()
        baseRotationDeg = animatedRotation
    } else {
        effectiveAngle = phaseAngleDeg
        baseRotationDeg = rotationDeg
    }

    // Subtle, weightless astronomical libration & glow shimmer — read strictly in draw/layer phase (0 recompositions)
    val driftState: androidx.compose.runtime.State<Float>?
    val pulseState: androidx.compose.runtime.State<Float>?
    if (subtleFloatMotion) {
        val infinite = rememberInfiniteTransition(label = "moon_ambient_libration")
        driftState = infinite.animateFloat(
            initialValue = -1.1f,
            targetValue = 1.1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12_000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "moon_libration_deg"
        )
        pulseState = infinite.animateFloat(
            initialValue = 0.92f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6_500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "moon_glow_pulse"
        )
    } else {
        driftState = null
        pulseState = null
    }

    val quantized = (((effectiveAngle % 360.0) + 360.0) % 360.0).roundToInt() % 360
    val illuminationFrac = ((1.0 - cos(quantized * PI / 180.0)) * 0.5).toFloat().coerceIn(0f, 1f)
    val moonImage = remember(quantized, renderPx, latitudeDeg < 0.0) {
        LunarSphereRenderer.renderMoonBitmap(
            phaseAngleDeg = quantized.toDouble(),
            sizePx = renderPx,
            latitudeDeg = latitudeDeg,
            context = context
        ).asImageBitmap()
    }

    // Reserve gentle transparent breathing room around the sphere when atmospheric halo is enabled
    // so the radial glow fades smoothly to 0% alpha with zero clipped rectangular edges.
    val outerBoxSize = if (showAtmosphericGlow) size * 1.24f else size

    Box(
        modifier = modifier.size(outerBoxSize),
        contentAlignment = Alignment.Center
    ) {
        if (showAtmosphericGlow || showStarryBackdrop) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val maxR = this.size.minDimension * 0.50f
                val glowPulse = pulseState?.value ?: 1f
                val intensity = (0.28f + illuminationFrac * 0.72f) * glowPulse
                val innerAlpha = (0.22f * intensity).coerceIn(0.05f, 0.28f)
                val midAlpha = (0.09f * intensity).coerceIn(0.02f, 0.13f)

                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color(0xFFEAF2FF).copy(alpha = innerAlpha),
                        0.58f to Color(0xFFA5C4F7).copy(alpha = midAlpha),
                        0.82f to Color(0xFF7B9CD6).copy(alpha = midAlpha * 0.35f),
                        1.0f to Color.Transparent,
                        center = center,
                        radius = maxR
                    ),
                    radius = maxR,
                    center = center
                )
            }
        }
        Image(
            bitmap = moonImage,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    val ambientDrift = if (animateTransitions) (driftState?.value ?: 0f) else 0f
                    rotationZ = baseRotationDeg + ambientDrift
                }
        )
    }
}
