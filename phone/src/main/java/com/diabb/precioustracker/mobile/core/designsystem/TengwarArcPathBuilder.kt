package com.diabb.precioustracker.mobile.core.designsystem

import android.graphics.Matrix
import android.graphics.Path
import androidx.core.graphics.PathParser
import com.diabb.precioustracker.shared.design.TengwarInscription
import com.diabb.precioustracker.shared.design.TengwarVectorInscriptions
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val FULL_CIRCLE_DEG = 360.0
private const val HALF_CIRCLE_DEG = 180.0
private const val TANGENT_OFFSET_DEG = 90f

internal data class TengwarArcLayout(
    val cx: Float,
    val cy: Float,
    val radius: Float,
    val startAngleDeg: Float,
    val sweepAngleDeg: Float,
    val arcFillRatio: Float,
    val textSize: Float,
    val vOffset: Float,
)

/**
 * Builds an [android.graphics.Path] containing pre-shaped Alcarin Tengwar (OFL-1.1) glyph clusters
 * curved along a circular arc. Replaces bundled TTF font loading completely.
 */
internal object TengwarArcPathBuilder {
    private val glyphPaths: List<Path> by lazy {
        TengwarVectorInscriptions.GLYPH_PATHS.mapIndexed { index, pathData ->
            checkNotNull(PathParser.createPathFromPathData(pathData)) {
                "Failed to parse pre-vectorized Tengwar glyph path at index $index"
            }
        }
    }

    fun buildArcPath(inscription: TengwarInscription, layout: TengwarArcLayout, outPath: Path) {
        outPath.rewind()
        val totalWidth = inscription.totalWidth.toFloat()
        if (layout.radius <= 0f || totalWidth <= 0f || layout.sweepAngleDeg <= 0f) return

        val arcLength = (2.0 * PI * layout.radius * (layout.sweepAngleDeg / FULL_CIRCLE_DEG)).toFloat()
        val targetWidth = arcLength * layout.arcFillRatio
        val hOffset = (arcLength - targetWidth) / 2f
        val scaleY = layout.textSize / TengwarVectorInscriptions.UPEM
        val scaleX = targetWidth / totalWidth

        val matrix = Matrix()
        val tempPath = Path()
        var cursorU = 0f

        for (cluster in inscription.clusters) {
            val advance = cluster.advance.toFloat()
            if (cluster.glyphs.isNotEmpty()) {
                val halfAdvance = advance * 0.5f
                val arcDist = hOffset + (cursorU + halfAdvance) * scaleX
                val angleDeg = layout.startAngleDeg + (arcDist / layout.radius) * (HALF_CIRCLE_DEG / PI).toFloat()
                val angleRad = Math.toRadians(angleDeg.toDouble())
                val px = layout.cx + (layout.radius * cos(angleRad)).toFloat()
                val py = layout.cy + (layout.radius * sin(angleRad)).toFloat()

                for (placement in cluster.glyphs) {
                    matrix.reset()
                    matrix.postTranslate(-halfAdvance + placement.dx, placement.dy.toFloat())
                    matrix.postSkew(TengwarVectorInscriptions.ITALIC_SKEW_X, 0f)
                    matrix.postScale(scaleX, scaleY)
                    matrix.postTranslate(0f, layout.vOffset)
                    matrix.postRotate(angleDeg + TANGENT_OFFSET_DEG)
                    matrix.postTranslate(px, py)

                    tempPath.set(glyphPaths[placement.glyphIndex])
                    tempPath.transform(matrix)
                    outPath.addPath(tempPath)
                }
            }
            cursorU += advance
        }
    }
}
