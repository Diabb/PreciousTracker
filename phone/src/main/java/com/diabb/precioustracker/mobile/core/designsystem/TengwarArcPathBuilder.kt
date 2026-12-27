package com.diabb.precioustracker.mobile.core.designsystem

import android.graphics.Matrix
import android.graphics.Path
import com.diabb.precioustracker.shared.design.TengwarInscription
import com.diabb.precioustracker.shared.design.TengwarVectorInscriptions
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val FULL_CIRCLE_DEG = 360.0
private const val HALF_CIRCLE_DEG = 180.0
private const val TANGENT_OFFSET_DEG = 90f

/**
 * Builds an [android.graphics.Path] containing pre-shaped Alcarin Tengwar (OFL-1.1) glyph clusters
 * curved along a circular arc. Replaces bundled TTF font loading completely.
 */
internal object TengwarArcPathBuilder {
    private val glyphPaths: List<Path> by lazy {
        TengwarVectorInscriptions.GLYPH_PATHS.map(::parsePath)
    }

    fun buildArcPath(
        inscription: TengwarInscription,
        cx: Float,
        cy: Float,
        radius: Float,
        startAngleDeg: Float,
        sweepAngleDeg: Float,
        arcFillRatio: Float,
        textSize: Float,
        vOffset: Float,
        outPath: Path,
    ) {
        outPath.rewind()
        val totalWidth = inscription.totalWidth.toFloat()
        if (radius <= 0f || totalWidth <= 0f || sweepAngleDeg <= 0f) return

        val arcLength = (2.0 * PI * radius * (sweepAngleDeg / FULL_CIRCLE_DEG)).toFloat()
        val targetWidth = arcLength * arcFillRatio
        val hOffset = (arcLength - targetWidth) / 2f
        val scaleY = textSize / TengwarVectorInscriptions.UPEM
        val scaleX = targetWidth / totalWidth

        val matrix = Matrix()
        val tempPath = Path()
        var cursorU = 0f

        for (cluster in inscription.clusters) {
            val advance = cluster.advance.toFloat()
            if (cluster.glyphs.isNotEmpty()) {
                val halfAdvance = advance * 0.5f
                val arcDist = hOffset + (cursorU + halfAdvance) * scaleX
                val angleDeg = startAngleDeg + (arcDist / radius) * (HALF_CIRCLE_DEG / PI).toFloat()
                val angleRad = Math.toRadians(angleDeg.toDouble())
                val px = cx + (radius * cos(angleRad)).toFloat()
                val py = cy + (radius * sin(angleRad)).toFloat()

                for (placement in cluster.glyphs) {
                    matrix.reset()
                    matrix.postTranslate(-halfAdvance + placement.dx, placement.dy.toFloat())
                    matrix.postSkew(TengwarVectorInscriptions.ITALIC_SKEW_X, 0f)
                    matrix.postScale(scaleX, scaleY)
                    matrix.postTranslate(0f, vOffset)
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

    @Suppress("CyclomaticComplexMethod")
    private fun parsePath(commands: String): Path {
        val path = Path()
        val tokens = commands.split(' ')
        var i = 0
        while (i < tokens.size) {
            when (tokens[i]) {
                "M" -> {
                    path.moveTo(tokens[i + 1].toFloat(), tokens[i + 2].toFloat())
                    i += 3
                }
                "L" -> {
                    path.lineTo(tokens[i + 1].toFloat(), tokens[i + 2].toFloat())
                    i += 3
                }
                "Q" -> {
                    path.quadTo(
                        tokens[i + 1].toFloat(),
                        tokens[i + 2].toFloat(),
                        tokens[i + 3].toFloat(),
                        tokens[i + 4].toFloat(),
                    )
                    i += 5
                }
                "C" -> {
                    path.cubicTo(
                        tokens[i + 1].toFloat(),
                        tokens[i + 2].toFloat(),
                        tokens[i + 3].toFloat(),
                        tokens[i + 4].toFloat(),
                        tokens[i + 5].toFloat(),
                        tokens[i + 6].toFloat(),
                    )
                    i += 7
                }
                "Z" -> {
                    path.close()
                    i += 1
                }
                else -> i += 1
            }
        }
        return path
    }
}
