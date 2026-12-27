package dev.koda.core.designsystem

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.rectangle
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath

object KodaPolygonShapes {
    val CirclePolygon: RoundedPolygon = RoundedPolygon.circle(numVertices = 8).normalized()

    val ScallopedCookiePolygon: RoundedPolygon = RoundedPolygon.star(
        numVerticesPerRadius = 8,
        innerRadius = 0.86f,
        rounding = CornerRounding(0.32f)
    ).normalized()

    val SquirclePolygon: RoundedPolygon = RoundedPolygon(
        numVertices = 4,
        rounding = CornerRounding(0.36f)
    ).normalized()

    val CloverPolygon: RoundedPolygon = RoundedPolygon.star(
        numVerticesPerRadius = 4,
        innerRadius = 0.72f,
        rounding = CornerRounding(0.42f)
    ).normalized()

    val ArtworkSquarePolygon: RoundedPolygon = RoundedPolygon.rectangle(
        width = 1f,
        height = 1f,
        rounding = CornerRounding(0.28f)
    ).normalized()

    val ArtworkCookiePolygon: RoundedPolygon = RoundedPolygon.star(
        numVerticesPerRadius = 10,
        innerRadius = 0.82f,
        rounding = CornerRounding(0.38f)
    ).normalized()

    val PlayPauseMorph: Morph = Morph(CirclePolygon, ScallopedCookiePolygon)
    val ArtworkVisualizerMorph: Morph = Morph(ArtworkSquarePolygon, ArtworkCookiePolygon)
}

class MorphPolygonShape(
    private val morph: Morph,
    private val progress: Float
) : Shape {
    private val matrix = Matrix()

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val androidPath = Path()
        morph.toPath(progress = progress.coerceIn(0f, 1f), path = androidPath)
        matrix.reset()
        matrix.setScale(size.width, size.height)
        androidPath.transform(matrix)
        return Outline.Generic(androidPath.asComposePath())
    }
}

class RotatingMorphShape(
    private val morph: Morph,
    private val progress: Float,
    private val rotationDegrees: Float
) : Shape {
    private val matrix = Matrix()
    private val fitMatrix = Matrix()
    private val bounds = RectF()

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val androidPath = Path()
        morph.toPath(progress = progress.coerceIn(0f, 1f), path = androidPath)

        val minDim = minOf(size.width, size.height)
        val offsetX = (size.width - minDim) / 2f
        val offsetY = (size.height - minDim) / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f

        matrix.reset()
        matrix.setScale(minDim, minDim)
        matrix.postTranslate(offsetX, offsetY)
        if (rotationDegrees != 0f) {
            matrix.postRotate(rotationDegrees, cx, cy)
        }
        androidPath.transform(matrix)

        // Guarantee zero clipping on any edge regardless of morph progress or rotation angle.
        androidPath.computeBounds(bounds, true)
        val maxRadiusX = maxOf(cx - bounds.left, bounds.right - cx)
        val maxRadiusY = maxOf(cy - bounds.top, bounds.bottom - cy)
        val halfW = size.width / 2f
        val halfH = size.height / 2f
        if (maxRadiusX > halfW || maxRadiusY > halfH) {
            val scaleX = if (maxRadiusX > 0f) halfW / maxRadiusX else 1f
            val scaleY = if (maxRadiusY > 0f) halfH / maxRadiusY else 1f
            val fitScale = minOf(scaleX, scaleY, 1f)
            fitMatrix.reset()
            fitMatrix.setScale(fitScale, fitScale, cx, cy)
            androidPath.transform(fitMatrix)
        }

        return Outline.Generic(androidPath.asComposePath())
    }
}

class StaticPolygonShape(
    private val polygon: RoundedPolygon
) : Shape {
    private val matrix = Matrix()

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val androidPath = Path()
        polygon.toPath(path = androidPath)
        matrix.reset()
        matrix.setScale(size.width, size.height)
        androidPath.transform(matrix)
        return Outline.Generic(androidPath.asComposePath())
    }
}
