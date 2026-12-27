package dev.koda.core.designsystem

import android.content.Context
import android.util.LruCache
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object KodaMotion {
    fun spatialSpring() = spring<Dp>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    fun scaleSpring() = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    fun effectsSpring() = spring<Color>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessLow
    )
}

@Immutable
data class ArtworkPalette(
    val backgroundTint: Color,
    val surfaceAccent: Color,
    val primaryAccent: Color,
    val onPrimaryAccent: Color
)

object PaletteExtractor {
    private val cache = LruCache<String, ArtworkPalette>(64)

    suspend fun extractPalette(
        context: Context,
        imageLoader: ImageLoader,
        artworkUri: String?,
        darkTheme: Boolean
    ): ArtworkPalette? {
        if (artworkUri.isNullOrBlank()) return null
        val cacheKey = "$artworkUri:$darkTheme"
        cache.get(cacheKey)?.let { return it }

        return withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .size(96, 96)
                    .allowHardware(false)
                    .build()
                val result = imageLoader.execute(request) as? SuccessResult ?: return@withContext null
                val bitmap = result.image.toBitmap()
                val palette = withContext(Dispatchers.Default) {
                    Palette.from(bitmap).maximumColorCount(12).generate()
                }
                val seed = palette.vibrantSwatch?.rgb
                    ?: palette.mutedSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb
                    ?: return@withContext null

                val bgHsl = FloatArray(3)
                ColorUtils.colorToHSL(seed, bgHsl)
                bgHsl[1] = bgHsl[1].coerceIn(0.18f, 0.48f)
                bgHsl[2] = if (darkTheme) 0.14f else 0.90f
                val bgTint = Color(ColorUtils.HSLToColor(bgHsl))

                val surfHsl = FloatArray(3)
                ColorUtils.colorToHSL(seed, surfHsl)
                surfHsl[1] = surfHsl[1].coerceIn(0.18f, 0.42f)
                surfHsl[2] = if (darkTheme) 0.22f else 0.83f
                val surfAccent = Color(ColorUtils.HSLToColor(surfHsl))

                val priHsl = FloatArray(3)
                ColorUtils.colorToHSL(seed, priHsl)
                priHsl[1] = priHsl[1].coerceIn(0.38f, 0.72f)
                priHsl[2] = if (darkTheme) 0.76f else 0.36f
                val priInt = ColorUtils.HSLToColor(priHsl)
                val priAccent = Color(priInt)
                val onPriAccent = if (darkTheme) Color(0xFF1E1412) else Color.White

                val out = ArtworkPalette(
                    backgroundTint = bgTint,
                    surfaceAccent = surfAccent,
                    primaryAccent = priAccent,
                    onPrimaryAccent = onPriAccent
                )
                cache.put(cacheKey, out)
                out
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun extractTintColor(
        context: Context,
        imageLoader: ImageLoader,
        artworkUri: String?,
        darkTheme: Boolean
    ): Color? = extractPalette(context, imageLoader, artworkUri, darkTheme)?.backgroundTint
}
